package dev.aladins.focustube.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dev.aladins.focustube.data.repository.DefaultRelevanceRepository
import dev.aladins.focustube.domain.usecase.BuildRoadmapUseCase
import dev.aladins.focustube.domain.usecase.DeleteRoadmapUseCase
import dev.aladins.focustube.domain.usecase.PersonaWork
import dev.aladins.focustube.domain.usecase.RefreshPicksUseCase
import dev.aladins.focustube.domain.usecase.SearchAiUseCase
import dev.aladins.focustube.domain.usecase.SyncChannelFeedUseCase

/** Every per-persona job, so a persona delete can wait for it and forget it (Milestone 8). */
@Module
@InstallIn(SingletonComponent::class)
interface PersonaWorkModule {
    @Binds @IntoSet
    fun picks(work: RefreshPicksUseCase): PersonaWork

    @Binds @IntoSet
    fun roadmap(work: BuildRoadmapUseCase): PersonaWork

    @Binds @IntoSet
    fun search(work: SearchAiUseCase): PersonaWork

    @Binds @IntoSet
    fun feedSync(work: SyncChannelFeedUseCase): PersonaWork

    @Binds @IntoSet
    fun relevance(work: DefaultRelevanceRepository): PersonaWork

    @Binds @IntoSet
    fun pendingRoadmapDeletes(work: DeleteRoadmapUseCase): PersonaWork
}
