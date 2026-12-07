package com.jetpackduba.gitnuro.data.git.repository

import com.jetpackduba.gitnuro.data.extensions.isMerging
import com.jetpackduba.gitnuro.data.extensions.isReverting
import com.jetpackduba.gitnuro.data.git.JGit
import com.jetpackduba.gitnuro.domain.interfaces.IPersistCommitMessageGitAction
import org.eclipse.jgit.lib.RepositoryState
import javax.inject.Inject

class PersistCommitMessageGitAction @Inject constructor(
    private val jgit: JGit,
) : IPersistCommitMessageGitAction {
    override suspend operator fun invoke(repositoryPath: String, message: String?) =
        jgit.provide(repositoryPath) { git ->
            val state = git.repository.repositoryState
            if (state.isMerging || state.isRebasing || state.isReverting) {
                git.repository.writeMergeCommitMsg(message)
            } else if (state == RepositoryState.SAFE) {
                val draftFile = java.io.File(
                    git.repository.directory,
                    com.jetpackduba.gitnuro.data.git.workspace.GITNURO_COMMIT_DRAFT_FILE,
                )

                if (message.isNullOrEmpty()) {
                    draftFile.delete()
                } else {
                    draftFile.writeText(message)
                }
            }
        }
}
