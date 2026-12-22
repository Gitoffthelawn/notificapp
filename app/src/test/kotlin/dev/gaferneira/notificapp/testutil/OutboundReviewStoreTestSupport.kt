package dev.gaferneira.notificapp.testutil

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.gaferneira.notificapp.core.data.repository.OutboundReviewRepositoryImpl
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.io.TempDir
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
abstract class OutboundReviewStoreTestSupport {
    @TempDir
    lateinit var dir: File

    internal fun TestScope.reviewStore() = OutboundReviewRepositoryImpl(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(dir, "outbound_review.preferences_pb") },
        UnconfinedTestDispatcher(testScheduler),
    )
}
