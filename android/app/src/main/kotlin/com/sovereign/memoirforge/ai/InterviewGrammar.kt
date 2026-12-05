// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ai

internal object InterviewGrammar {
    val INTERVIEW = """
        root ::= listenMore | probe | echoBack | logMetadata | flagContradiction

        listenMore ::= "{" ws "\"action\"" ws ":" ws "\"LISTEN_MORE\"" ws "}" ws
        probe ::= "{" ws "\"action\"" ws ":" ws "\"PROBE\"" ws "," ws "\"spoken_text\"" ws ":" ws string ws "," ws "\"target_gap\"" ws ":" ws string ws "}" ws
        echoBack ::= "{" ws "\"action\"" ws ":" ws "\"ECHO_BACK\"" ws "," ws "\"spoken_text\"" ws ":" ws string ws "," ws "\"echo_mode\"" ws ":" ws ("\"RAW\"" | "\"POLISHED\"") ws "}" ws
        logMetadata ::= "{" ws "\"action\"" ws ":" ws "\"LOG_METADATA\"" ws "," ws "\"extracted_entities\"" ws ":" ws entityArray ws "," ws "\"new_open_loop\"" ws ":" ws (string | "null" ws) "}" ws
        flagContradiction ::= "{" ws "\"action\"" ws ":" ws "\"FLAG_CONTRADICTION\"" ws "," ws "\"spoken_text\"" ws ":" ws string ws "," ws "\"target_gap\"" ws ":" ws string ws "}" ws

        entityArray ::= "[" ws (entity ("," ws entity)*)? "]" ws
        entity ::= "{" ws "\"type\"" ws ":" ws ("\"PERSON\"" | "\"PLACE\"" | "\"EVENT\"") ws "," ws "\"real_name\"" ws ":" ws string ws "}" ws

        string ::= "\"" ( [^"\\\x7F\x00-\x1F] | "\\" ( ["\\/bfnrt] | "u" [0-9a-fA-F]{4} ) )* "\"" ws
        ws ::= | " " | "\n" [ \t]{0,20}
    """.trimIndent()

    val DISTILLATION = """
        root ::= "{" ws "\"suggested_title\"" ws ":" ws string ws "," ws "\"open_loops\"" ws ":" ws stringArray ws "}" ws
        stringArray ::= "[" ws (string ("," ws string)*)? "]" ws
        string ::= "\"" ( [^"\\\x7F\x00-\x1F] | "\\" ( ["\\/bfnrt] | "u" [0-9a-fA-F]{4} ) )* "\"" ws
        ws ::= | " " | "\n" [ \t]{0,20}
    """.trimIndent()
}
