// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

#include <jni.h>
#include <android/log.h>
#include <sys/resource.h>
#include <unistd.h>
#include <algorithm>
#include <atomic>
#include <chrono>
#include <fstream>
#include <mutex>
#include <sstream>
#include <stdexcept>
#include <string>
#include <thread>
#include <vector>
#include "llama.h"

namespace {
using Clock = std::chrono::steady_clock;
constexpr int MAX_CONTEXT = 2048;
constexpr int MAX_THREADS = 2;
constexpr int MAX_BATCH = 128;
constexpr long long MAX_MODEL_BYTES = 1100000000LL;
constexpr long long MAX_GENERATION_MS = 60000;
#ifndef MEMOIRFORGE_NATIVE_LOGS
#define MEMOIRFORGE_NATIVE_LOGS 0
#endif
std::mutex mutex;
std::atomic<unsigned long long> epoch{0};
std::atomic<unsigned long long> operation_epoch{0};
bool backend_ready = false;
unsigned long long load_count = 0;

struct Engine {
    llama_model * model = nullptr;
    const llama_vocab * vocab = nullptr;
    llama_context * context = nullptr;
    std::string path;
    std::string prefix;
    int prefix_tokens = 0;
    int context_tokens = 0;
    int threads = 0;
};
Engine engine;

long long elapsed_ms(Clock::time_point start) {
    return std::chrono::duration_cast<std::chrono::milliseconds>(Clock::now() - start).count();
}

std::string bytes(JNIEnv * env, jbyteArray input) {
    if (!input) throw std::runtime_error("Missing UTF-8 input");
    const auto length = env->GetArrayLength(input);
    std::string result(static_cast<size_t>(length), '\0');
    env->GetByteArrayRegion(input, 0, length, reinterpret_cast<jbyte *>(result.data()));
    if (env->ExceptionCheck()) throw std::runtime_error("JNI byte copy failed");
    return result;
}

jbyteArray result(JNIEnv * env, const std::string & value) {
    auto output = env->NewByteArray(static_cast<jsize>(value.size()));
    if (output) env->SetByteArrayRegion(output, 0, static_cast<jsize>(value.size()),
                                      reinterpret_cast<const jbyte *>(value.data()));
    return output;
}

std::string quoted(const std::string & input) {
    static constexpr char hex[] = "0123456789abcdef";
    std::string out = "\"";
    for (unsigned char c : input) {
        if (c == '"' || c == '\\') { out += '\\'; out += static_cast<char>(c); }
        else if (c < 32) { out += "\\u00"; out += hex[c >> 4]; out += hex[c & 15]; }
        else out += static_cast<char>(c);
    }
    return out + "\"";
}

jbyteArray failure(JNIEnv * env, const std::exception & exception) {
    return result(env, "{\"error\":" + quoted(exception.what()) + "}");
}

bool aborted(void *) { return epoch.load() != operation_epoch.load(); }
void ensure_active(unsigned long long expected) {
    if (epoch.load() != expected) throw std::runtime_error("GGUF_CANCELLED");
}
bool load_progress(float, void * expected) {
    return epoch.load() == *static_cast<const unsigned long long *>(expected);
}

long long peak_rss_kib() {
    std::ifstream status("/proc/self/status");
    std::string line;
    while (std::getline(status, line)) {
        if (line.rfind("VmHWM:", 0) == 0) {
            std::istringstream value(line.substr(6));
            long long kib = 0;
            if (value >> kib) return kib;
        }
    }
    rusage usage{};
    return getrusage(RUSAGE_SELF, &usage) == 0 ? usage.ru_maxrss : 0;
}

void native_log(ggml_log_level level, const char * text, void *) {
#if MEMOIRFORGE_NATIVE_LOGS
    if (level < GGML_LOG_LEVEL_INFO) return;
    int priority = level == GGML_LOG_LEVEL_ERROR ? ANDROID_LOG_ERROR :
        level == GGML_LOG_LEVEL_WARN ? ANDROID_LOG_WARN : ANDROID_LOG_INFO;
    __android_log_print(priority, "MemoirForgeLlamaNative", "%s", text);
#else
    (void) level;
    (void) text;
#endif
}

void capture_stderr() {
#if !MEMOIRFORGE_NATIVE_LOGS
    return;
#endif
    static std::once_flag once;
    std::call_once(once, [] {
        int descriptors[2] = {-1, -1};
        if (pipe(descriptors) != 0) return;
        dup2(descriptors[1], STDERR_FILENO);
        close(descriptors[1]);
        std::thread([read_fd = descriptors[0]] {
            char buffer[512];
            std::string pending;
            ssize_t count = 0;
            while ((count = read(read_fd, buffer, sizeof(buffer))) > 0) {
                pending.append(buffer, static_cast<size_t>(count));
                size_t newline;
                while ((newline = pending.find('\n')) != std::string::npos) {
                    __android_log_print(ANDROID_LOG_ERROR, "MemoirForgeLlamaNative", "%s",
                        pending.substr(0, newline).c_str());
                    pending.erase(0, newline + 1);
                }
                if (pending.size() > 2048) {
                    __android_log_print(ANDROID_LOG_ERROR, "MemoirForgeLlamaNative", "%s", pending.c_str());
                    pending.clear();
                }
            }
        }).detach();
    });
}

void clear_all() {
    if (engine.context) llama_memory_clear(llama_get_memory(engine.context), true);
    engine.prefix.clear();
    engine.prefix_tokens = 0;
}

void release() {
    if (engine.context) llama_free(engine.context);
    if (engine.model) llama_model_free(engine.model);
    engine = Engine{};
}

bool prefix_valid() {
    if (!engine.context || engine.prefix_tokens <= 0) return false;
    auto memory = llama_get_memory(engine.context);
    return llama_memory_seq_pos_min(memory, 0) == 0 &&
        llama_memory_seq_pos_max(memory, 0) >= engine.prefix_tokens - 1;
}

void trim_suffix() {
    if (!prefix_valid()) throw std::runtime_error("GGUF_PREFIX_NOT_ENCODED");
    if (!llama_memory_seq_rm(llama_get_memory(engine.context), 0, engine.prefix_tokens, -1))
        throw std::runtime_error("GGUF_PREFIX_TRIM_UNSUPPORTED");
}

std::vector<llama_token> tokenize(const std::string & text, bool add_special, bool parse_special) {
    if (!engine.vocab) throw std::runtime_error("GGUF_NOT_LOADED");
    std::vector<llama_token> tokens(std::max<size_t>(text.size() + 8, MAX_CONTEXT));
    int count = llama_tokenize(engine.vocab, text.data(), static_cast<int32_t>(text.size()),
        tokens.data(), static_cast<int32_t>(tokens.size()), add_special, parse_special);
    if (count < 0) {
        tokens.resize(static_cast<size_t>(-count));
        count = llama_tokenize(engine.vocab, text.data(), static_cast<int32_t>(text.size()),
            tokens.data(), static_cast<int32_t>(tokens.size()), add_special, parse_special);
    }
    if (count < 0) throw std::runtime_error("GGUF_TOKENIZE_FAILED");
    tokens.resize(static_cast<size_t>(count));
    return tokens;
}

void decode(const llama_token * tokens, int count, int start_position) {
    for (int offset = 0; offset < count; offset += MAX_BATCH) {
        if (aborted(nullptr)) throw std::runtime_error("GGUF_CANCELLED");
        const int size = std::min(MAX_BATCH, count - offset);
        llama_batch batch = llama_batch_init(size, 0, 1);
        batch.n_tokens = size;
        for (int i = 0; i < size; ++i) {
            batch.token[i] = tokens[offset + i];
            batch.pos[i] = start_position + offset + i;
            batch.n_seq_id[i] = 1;
            batch.seq_id[i][0] = 0;
            batch.logits[i] = offset + i == count - 1;
        }
        const int code = llama_decode(engine.context, batch);
        llama_synchronize(engine.context);
        llama_batch_free(batch);
        if (code != 0) throw std::runtime_error(code == 2 ? "GGUF_CANCELLED" : "GGUF_DECODE_FAILED");
    }
}

std::string piece(llama_token token) {
    std::vector<char> buffer(256);
    int size = llama_token_to_piece(engine.vocab, token, buffer.data(), static_cast<int>(buffer.size()), 0, false);
    if (size < 0) {
        buffer.resize(static_cast<size_t>(-size));
        size = llama_token_to_piece(engine.vocab, token, buffer.data(), static_cast<int>(buffer.size()), 0, false);
    }
    if (size < 0) throw std::runtime_error("GGUF_TOKEN_PIECE_FAILED");
    return std::string(buffer.data(), static_cast<size_t>(size));
}
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_sovereign_memoirforge_ai_NativeMethods_load(
    JNIEnv * env, jclass, jbyteArray path_bytes, jint context, jint threads) {
    std::lock_guard<std::mutex> lock(mutex);
    try {
        auto op_epoch = epoch.load();
        operation_epoch.store(op_epoch);
        if (context < 256 || context > MAX_CONTEXT || threads < 1 || threads > MAX_THREADS)
            throw std::runtime_error("GGUF_INVALID_COMPACT_CONFIG");
        auto path = bytes(env, path_bytes);
        ensure_active(op_epoch);
        std::ifstream file(path, std::ios::binary | std::ios::ate);
        const auto size = file ? static_cast<long long>(file.tellg()) : -1LL;
        if (size <= 0 || size > MAX_MODEL_BYTES) throw std::runtime_error("GGUF_INVALID_MODEL_SIZE");
        if (engine.model && engine.path == path && engine.context_tokens == context && engine.threads == threads) {
            return result(env, "{\"load_ms\":0,\"model_load_count\":" + std::to_string(load_count) +
                ",\"rss_kib\":" + std::to_string(peak_rss_kib()) + "}");
        }
        release();
        if (!backend_ready) {
            capture_stderr();
            llama_log_set(native_log, nullptr);
            llama_backend_init();
            backend_ready = true;
        }
        const auto start = Clock::now();
        ensure_active(op_epoch);
        auto params = llama_model_default_params();
        params.n_gpu_layers = 0;
        params.load_mode = LLAMA_LOAD_MODE_MMAP;
        params.progress_callback = load_progress;
        params.progress_callback_user_data = &op_epoch;
        auto model = llama_model_load_from_file(path.c_str(), params);
        if (!model) throw std::runtime_error("GGUF_LOAD_FAILED_OR_CANCELLED");
        try {
            ensure_active(op_epoch);
        } catch (...) {
            llama_model_free(model);
            throw;
        }
        auto ctx_params = llama_context_default_params();
        ctx_params.n_ctx = static_cast<uint32_t>(context);
        ctx_params.n_batch = MAX_BATCH;
        ctx_params.n_ubatch = MAX_BATCH;
        ctx_params.n_threads = threads;
        ctx_params.n_threads_batch = threads;
        ctx_params.offload_kqv = false;
        ctx_params.op_offload = false;
        ctx_params.abort_callback = aborted;
        ctx_params.abort_callback_data = nullptr;
        auto ctx = llama_init_from_model(model, ctx_params);
        if (!ctx) { llama_model_free(model); throw std::runtime_error("GGUF_CONTEXT_FAILED"); }
        engine.model = model;
        engine.context = ctx;
        engine.vocab = llama_model_get_vocab(model);
        engine.path = path;
        engine.context_tokens = context;
        engine.threads = threads;
        ++load_count;
        const auto ms = elapsed_ms(start);
#if MEMOIRFORGE_NATIVE_LOGS
        __android_log_print(ANDROID_LOG_INFO, "MemoirForgeLlama",
            "load_ms=%lld model_load_count=%llu n_ctx=%d threads=%d gpu_layers=0", ms, load_count, context, threads);
#endif
        return result(env, "{\"load_ms\":" + std::to_string(ms) +
            ",\"model_load_count\":" + std::to_string(load_count) +
            ",\"rss_kib\":" + std::to_string(peak_rss_kib()) + "}");
    } catch (const std::exception & error) { release(); return failure(env, error); }
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sovereign_memoirforge_ai_NativeMethods_countTokens(
    JNIEnv * env, jclass, jbyteArray prefix_bytes, jbyteArray suffix_bytes) {
    std::lock_guard<std::mutex> lock(mutex);
    try {
        return static_cast<jint>(tokenize(bytes(env, prefix_bytes), true, true).size() +
            tokenize(bytes(env, suffix_bytes), false, true).size());
    } catch (const std::exception &) { return -1; }
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_sovereign_memoirforge_ai_NativeMethods_encodePrefix(JNIEnv * env, jclass, jbyteArray prefix_bytes, jlong expected_epoch) {
    std::lock_guard<std::mutex> lock(mutex);
    try {
        const auto expected = static_cast<unsigned long long>(expected_epoch);
        if (epoch.load() != expected) throw std::runtime_error("GGUF_CANCELLED");
        operation_epoch.store(expected);
        const auto prefix = bytes(env, prefix_bytes);
        ensure_active(expected);
        const bool cached = prefix == engine.prefix && prefix_valid();
        long long ms = 0;
        if (!cached) {
            const auto tokens = tokenize(prefix, true, true);
            ensure_active(expected);
            if (tokens.empty() || static_cast<int>(tokens.size()) >= engine.context_tokens)
                throw std::runtime_error("GGUF_PREFIX_TOO_LARGE");
            clear_all();
            const auto start = Clock::now();
            decode(tokens.data(), static_cast<int>(tokens.size()), 0);
            ms = elapsed_ms(start);
            engine.prefix = prefix;
            engine.prefix_tokens = static_cast<int>(tokens.size());
        }
#if MEMOIRFORGE_NATIVE_LOGS
        __android_log_print(ANDROID_LOG_INFO, "MemoirForgeLlama",
            "prefix_ms=%lld prefix_tokens=%d cache_hit=%d model_load_count=%llu",
            ms, engine.prefix_tokens, cached ? 1 : 0, load_count);
#endif
        return result(env, "{\"prefix_ms\":" + std::to_string(ms) +
            ",\"prefix_tokens\":" + std::to_string(engine.prefix_tokens) +
            ",\"cache_hit\":" + (cached ? "true" : "false") +
            ",\"model_load_count\":" + std::to_string(load_count) + "}");
    } catch (const std::exception & error) { clear_all(); return failure(env, error); }
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_sovereign_memoirforge_ai_NativeMethods_generateConstrained(
    JNIEnv * env, jclass, jbyteArray suffix_bytes, jbyteArray grammar_bytes, jint maximum, jlong expected_epoch) {
    std::lock_guard<std::mutex> lock(mutex);
    llama_sampler * sampler = nullptr;
    try {
        const auto expected = static_cast<unsigned long long>(expected_epoch);
        if (epoch.load() != expected) throw std::runtime_error("GGUF_CANCELLED");
        operation_epoch.store(expected);
        if (maximum < 1 || maximum > 512) throw std::runtime_error("GGUF_INVALID_OUTPUT_BUDGET");
        const auto suffix = tokenize(bytes(env, suffix_bytes), false, true);
        ensure_active(expected);
        const auto grammar = bytes(env, grammar_bytes);
        ensure_active(expected);
        if (suffix.empty() || engine.prefix_tokens + static_cast<int>(suffix.size()) + maximum > engine.context_tokens)
            throw std::runtime_error("GGUF_CONTEXT_OVERFLOW");
        trim_suffix();
        ensure_active(expected);
        auto grammar_sampler = llama_sampler_init_grammar(engine.vocab, grammar.c_str(), "root");
        if (!grammar_sampler) throw std::runtime_error("GGUF_GRAMMAR_FAILED");
        sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
        llama_sampler_chain_add(sampler, grammar_sampler);
        llama_sampler_chain_add(sampler, llama_sampler_init_top_k(40));
        llama_sampler_chain_add(sampler, llama_sampler_init_top_p(0.9f, 1));
        llama_sampler_chain_add(sampler, llama_sampler_init_temp(0.2f));
        llama_sampler_chain_add(sampler, llama_sampler_init_dist(42));
        ensure_active(expected);
        const auto prefill = Clock::now();
        decode(suffix.data(), static_cast<int>(suffix.size()), engine.prefix_tokens);
        const auto suffix_ms = elapsed_ms(prefill);
        const auto generation_start = Clock::now();
        std::string output;
        int generated = 0;
        long long first_token_ms = 0;
        int position = engine.prefix_tokens + static_cast<int>(suffix.size());
        while (generated < maximum && elapsed_ms(generation_start) < MAX_GENERATION_MS) {
            if (aborted(nullptr)) throw std::runtime_error("GGUF_CANCELLED");
            const auto token = llama_sampler_sample(sampler, engine.context, -1);
            if (generated == 0) first_token_ms = elapsed_ms(generation_start);
            if (llama_vocab_is_eog(engine.vocab, token)) break;
            output += piece(token);
            ++generated;
            decode(&token, 1, position++);
        }
        const auto generation_ms = elapsed_ms(generation_start);
        const double rate = generation_ms > 0 ? generated * 1000.0 / generation_ms : 0;
        llama_sampler_free(sampler);
        sampler = nullptr;
        std::ostringstream json;
        json << "{\"output\":" << quoted(output) << ",\"prefix_ms\":0,\"cache_hit\":true"
             << ",\"suffix_ms\":" << suffix_ms << ",\"generation_ms\":" << generation_ms
             << ",\"first_token_ms\":" << first_token_ms
             << ",\"generated_tokens\":" << generated << ",\"tokens_per_second\":" << rate
             << ",\"prefix_tokens\":" << engine.prefix_tokens << ",\"suffix_tokens\":" << suffix.size()
             << ",\"peak_rss_kib\":" << peak_rss_kib() << ",\"model_load_count\":" << load_count << "}";
#if MEMOIRFORGE_NATIVE_LOGS
        __android_log_print(ANDROID_LOG_INFO, "MemoirForgeLlama",
            "prefix_ms=0 suffix_ms=%lld first_token_ms=%lld generated=%d generation_ms=%lld tok_s=%.3f peak_rss_kib=%lld model_load_count=%llu",
            suffix_ms, first_token_ms, generated, generation_ms, rate, peak_rss_kib(), load_count);
#endif
        return result(env, json.str());
    } catch (const std::exception & error) {
        if (sampler) llama_sampler_free(sampler);
        if (prefix_valid()) {
            if (engine.context) llama_memory_seq_rm(llama_get_memory(engine.context), 0, engine.prefix_tokens, -1);
        }
        return failure(env, error);
    }
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_sovereign_memoirforge_ai_NativeMethods_currentEpoch(JNIEnv *, jclass) {
    return static_cast<jlong>(epoch.load());
}

extern "C" JNIEXPORT void JNICALL
Java_com_sovereign_memoirforge_ai_NativeMethods_cancel(JNIEnv *, jclass) { epoch.fetch_add(1); }

extern "C" JNIEXPORT void JNICALL
Java_com_sovereign_memoirforge_ai_NativeMethods_unload(JNIEnv *, jclass) {
    epoch.fetch_add(1);
    std::lock_guard<std::mutex> lock(mutex);
    release();
}
