package com.jetpackduba.gitnuro.data.git.log

import com.jetpackduba.gitnuro.data.git.JGit
import com.jetpackduba.gitnuro.domain.interfaces.IRedoLastCommitGitAction
import org.eclipse.jgit.api.ResetCommand
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.revwalk.RevWalk
import javax.inject.Inject

class RedoLastCommitGitAction @Inject constructor(
    private val jgit: JGit,
) : IRedoLastCommitGitAction {
    override suspend operator fun invoke(repositoryPath: String) =
        jgit.provide(repositoryPath) { git ->
            val repository = git.repository
            val head = repository.resolve(Constants.HEAD)
            val origHead = repository.resolve("ORIG_HEAD")

            val canRedo = head != null && origHead != null && head != origHead &&
                    RevWalk(repository).use { walk ->
                        walk.isMergedInto(walk.parseCommit(head), walk.parseCommit(origHead))
                    }

            if (canRedo) {
                git
                    .reset()
                    .setMode(ResetCommand.ResetType.SOFT)
                    .setRef(origHead.name)
                    .call()
            }

            canRedo
        }
}
