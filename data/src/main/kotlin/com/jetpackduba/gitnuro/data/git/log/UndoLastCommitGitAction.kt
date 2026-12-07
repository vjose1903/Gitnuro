package com.jetpackduba.gitnuro.data.git.log

import com.jetpackduba.gitnuro.data.git.JGit
import com.jetpackduba.gitnuro.domain.interfaces.IUndoLastCommitGitAction
import org.eclipse.jgit.api.ResetCommand
import javax.inject.Inject

class UndoLastCommitGitAction @Inject constructor(
    private val jgit: JGit,
) : IUndoLastCommitGitAction {
    override suspend operator fun invoke(repositoryPath: String) =
        jgit.provide(repositoryPath) { git ->
            val parent = git.repository.resolve("HEAD~1")

            if (parent == null) {
                false
            } else {
                git
                    .reset()
                    .setMode(ResetCommand.ResetType.SOFT)
                    .setRef(parent.name)
                    .call()

                true
            }
        }
}
