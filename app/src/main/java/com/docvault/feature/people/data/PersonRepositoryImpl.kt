package com.docvault.feature.people.data

import com.docvault.feature.people.domain.Person
import com.docvault.feature.people.domain.PersonNameTakenException
import com.docvault.feature.people.domain.PersonRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

fun PersonEntity.toDomain(documentCount: Int = 0): Person = Person(
    id = id,
    name = name,
    colorHex = colorHex,
    sortOrder = sortOrder,
    createdAt = createdAt,
    documentCount = documentCount,
)

@Singleton
class PersonRepositoryImpl @Inject constructor(
    private val personDao: PersonDao,
) : PersonRepository {

    override fun observeAll(): Flow<List<Person>> =
        personDao.observeAllWithCounts().map { rows -> rows.map { it.person.toDomain(it.documentCount) } }

    override suspend fun getById(id: Long): Person? = personDao.getById(id)?.toDomain()

    override suspend fun add(name: String, colorHex: String): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Name must not be blank" }
        if (personDao.isNameTaken(cleanName)) throw PersonNameTakenException(cleanName)
        return personDao.insert(
            PersonEntity(
                name = cleanName,
                colorHex = colorHex,
                sortOrder = personDao.maxSortOrder() + 1,
                createdAt = Instant.now(),
            ),
        )
    }

    override suspend fun update(person: Person) {
        val cleanName = person.name.trim()
        require(cleanName.isNotEmpty()) { "Name must not be blank" }
        if (personDao.isNameTaken(cleanName, excludeId = person.id)) throw PersonNameTakenException(cleanName)
        val stored = personDao.getById(person.id) ?: return
        personDao.update(stored.copy(name = cleanName, colorHex = person.colorHex))
    }

    override suspend fun delete(id: Long) {
        personDao.deleteById(id)
    }

    override suspend fun reorder(orderedIds: List<Long>) {
        personDao.reorder(orderedIds)
    }
}
