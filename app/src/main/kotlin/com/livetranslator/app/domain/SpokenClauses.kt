package com.livetranslator.app.domain

class SpokenClauses {
    private val spoken = linkedSetOf<String>()

    fun takeFresh(clauses: List<String>): List<String> =
        clauses.filter { clause -> clause.isNotBlank() && spoken.add(clause) }

    fun clear() {
        spoken.clear()
    }
}
