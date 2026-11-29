package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.domain.model.PersonaSaveResult
import dev.aladins.focustube.domain.repository.PersonaRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Changes a persona's name and goal after validating them (trimmed; blank goal = no goal). A new
 * goal re-sorts the persona's channel feed in the background.
 */
class UpdatePersonaUseCase @Inject constructor(
    private val repository: PersonaRepository,
    private val validate: ValidatePersonaInputUseCase,
    private val syncFeed: SyncChannelFeedUseCase
) {
    suspend operator fun invoke(id: Long, name: String, goal: String): PersonaSaveResult {
        val otherNames = repository.observeActive().first().filter { it.id != id }.map { it.name }
        val errors = validate(name, goal, otherNames)
        if (!errors.isValid) return PersonaSaveResult.Invalid(errors)

        val oldGoal = repository.observe(id).first()?.goal
        val newGoal = goal.trim().ifEmpty { null }
        repository.update(id, name.trim(), newGoal)
        if (newGoal != null && newGoal != oldGoal) syncFeed.launch(id)
        return PersonaSaveResult.Saved(id)
    }
}
