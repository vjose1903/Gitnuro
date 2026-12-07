package com.jetpackduba.gitnuro.data.git.branches

import com.jetpackduba.gitnuro.data.git.JGit
import com.jetpackduba.gitnuro.domain.exceptions.BranchCannotFastForwardException
import com.jetpackduba.gitnuro.domain.exceptions.UncommittedChangesDetectedException
import com.jetpackduba.gitnuro.domain.interfaces.IFastForwardBranchGitAction
import com.jetpackduba.gitnuro.domain.models.Branch
import org.eclipse.jgit.api.MergeCommand
import org.eclipse.jgit.api.MergeResult
import org.eclipse.jgit.lib.RefUpdate
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.revwalk.RevWalk
import javax.inject.Inject

class FastForwardBranchGitAction @Inject constructor(
    private val jgit: JGit,
) : IFastForwardBranchGitAction {
    override suspend fun canFastForward(repositoryPath: String, target: Branch, source: Branch) =
        jgit.provide(repositoryPath) { git ->
            val repository = git.repository
            val targetId = repository.resolve(target.name)
            val sourceId = repository.resolve(source.name)

            if (targetId == null || sourceId == null || targetId == sourceId) {
                false
            } else {
                RevWalk(repository).use { walk ->
                    walk.isMergedInto(walk.parseCommit(targetId), walk.parseCommit(sourceId))
                }
            }
        }

    override suspend operator fun invoke(
        repositoryPath: String,
        target: Branch,
        source: Branch,
        isTargetCurrent: Boolean,
    ) = jgit.provide(repositoryPath) { git ->
        val repository = git.repository
        val sourceId = repository.resolve(source.name)
            ?: throw BranchCannotFastForwardException("Branch \"${source.simpleName}\" not found")

        if (isTargetCurrent) {
            val result = git
                .merge()
                .include(sourceId)
                .setFastForward(MergeCommand.FastForwardMode.FF_ONLY)
                .call()

            when (result.mergeStatus) {
                MergeResult.MergeStatus.FAST_FORWARD, MergeResult.MergeStatus.ALREADY_UP_TO_DATE -> Unit
                MergeResult.MergeStatus.FAILED -> throw UncommittedChangesDetectedException(
                    "Fast-forward failed, makes sure your repository doesn't contain uncommitted changes."
                )

                else -> throw BranchCannotFastForwardException(
                    "\"${target.simpleName}\" cannot be fast-forwarded to \"${source.simpleName}\"."
                )
            }
        } else {
            fastForwardRef(repository, target, source, sourceId)
        }
    }

    private fun fastForwardRef(
        repository: Repository,
        target: Branch,
        source: Branch,
        sourceId: org.eclipse.jgit.lib.ObjectId,
    ) {
        val targetId = repository.resolve(target.name)
            ?: throw BranchCannotFastForwardException("Branch \"${target.simpleName}\" not found")

        RevWalk(repository).use { walk ->
            if (!walk.isMergedInto(walk.parseCommit(targetId), walk.parseCommit(sourceId))) {
                throw BranchCannotFastForwardException(
                    "\"${target.simpleName}\" cannot be fast-forwarded to \"${source.simpleName}\"."
                )
            }

            val update = repository.updateRef(target.name)
            update.setNewObjectId(sourceId)
            update.setExpectedOldObjectId(targetId)
            update.setRefLogMessage("fast-forward to ${source.simpleName}", false)

            val result = update.update(walk)
            if (result != RefUpdate.Result.FAST_FORWARD) {
                throw BranchCannotFastForwardException("Could not update \"${target.simpleName}\": $result")
            }
        }
    }
}
