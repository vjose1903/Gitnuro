package com.jetpackduba.gitnuro.data.git.workspace

import com.jetpackduba.gitnuro.data.git.JGit
import com.jetpackduba.gitnuro.domain.errors.AppError
import com.jetpackduba.gitnuro.domain.errors.Either
import com.jetpackduba.gitnuro.domain.interfaces.IGetPersistedCommitMessagesGitAction
import com.jetpackduba.gitnuro.domain.models.PersistedCommitMessage
import javax.inject.Inject

const val GITNURO_COMMIT_DRAFT_FILE = "GITNURO_COMMIT_DRAFT"

class GetPersistedCommitMessagesGitAction @Inject constructor(
    private val jgit: JGit,
) : IGetPersistedCommitMessagesGitAction {
    override suspend fun invoke(repositoryPath: String): Either<PersistedCommitMessage, AppError> {
        return jgit.provide(repositoryPath) { git ->
            // COMMIT_EDITMSG is rewritten by every git client with the message of the last commit, so it can't be
            // used as a draft. Gitnuro keeps its own draft file instead.
            val draftFile = java.io.File(git.repository.directory, GITNURO_COMMIT_DRAFT_FILE)
            val commitMessage = if (draftFile.exists()) draftFile.readText() else null
            val mergeMessage = git.repository.readMergeCommitMsg()
            val squashMessage = git.repository.readSquashCommitMsg()

            PersistedCommitMessage(commitMessage, mergeMessage, squashMessage)
        }
    }
}