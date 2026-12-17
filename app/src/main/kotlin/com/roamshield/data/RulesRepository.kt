package com.roamshield.data

import com.roamshield.engine.Rule
import com.roamshield.engine.RuleSet
import com.roamshield.engine.RulesBackup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Rules from the database, plus a compiled [RuleSet] kept in memory so that a call can be
 * screened without waiting for the database.
 */
class RulesRepository(private val dao: RuleDao) {

    val rules: Flow<List<Rule>> = dao.observeAll().map { list -> list.map { it.toRule() } }

    @Volatile
    private var cache: RuleSet? = null

    /** Called whenever the rules table changes. */
    fun onRulesChanged(rules: List<Rule>, homeRegion: String) {
        cache = RuleSet(rules, homeRegion)
    }

    suspend fun ruleSet(homeRegion: String): RuleSet {
        cache?.let { if (it.homeRegion == homeRegion) return it }
        val fresh = RuleSet(dao.getAll().map { it.toRule() }, homeRegion)
        cache = fresh
        return fresh
    }

    fun invalidate() {
        cache = null
    }

    suspend fun save(rule: Rule): Long {
        val stamped = if (rule.createdAt == 0L) rule.copy(createdAt = System.currentTimeMillis()) else rule
        return if (stamped.id == 0L) {
            dao.insert(RuleEntity.from(stamped)).also { invalidate() }
        } else {
            dao.update(RuleEntity.from(stamped))
            invalidate()
            stamped.id
        }
    }

    suspend fun delete(rule: Rule) {
        dao.delete(RuleEntity.from(rule))
        invalidate()
    }

    suspend fun exportJson(): String =
        RulesBackup.encode(dao.getAll().map { it.toRule() }, System.currentTimeMillis())

    /** Adds the rules from a backup to the current ones. Returns how many were added. */
    suspend fun importJson(text: String, replace: Boolean): Int {
        val backup = RulesBackup.decode(text)
        val now = System.currentTimeMillis()
        val entities = backup.rules.map { RuleEntity.from(it.copy(id = 0, createdAt = if (it.createdAt == 0L) now else it.createdAt)) }
        if (replace) dao.replaceAll(entities) else dao.insertAll(entities)
        invalidate()
        return entities.size
    }
}
