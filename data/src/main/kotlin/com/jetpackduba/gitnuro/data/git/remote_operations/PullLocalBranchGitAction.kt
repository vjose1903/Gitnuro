package com.jetpackduba.gitnuro.data.git.remote_operations

import com.jetpackduba.gitnuro.data.git.JGit
import com.jetpackduba.gitnuro.domain.exceptions.BranchCannotFastForwardException
import com.jetpackduba.gitnuro.domain.interfaces.IPullLocalBranchGitAction
import com.jetpackduba.gitnuro.domain.models.Branch
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.lib.RefUpdate
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.transport.CredentialsProvider
import javax.inject.Inject

class PullLocalBranchGitAction @Inject constructor(
    private val handleTransportGitAction: HandleTransportGitAction,
    private val jgit: JGit,
) : IPullLocalBranchGitAction {
    override suspend operator fun invoke(repositoryPath: String, branch: Branch) =
        jgit.provide(repositoryPath) { git ->
            val tracking = branch.trackingBranch
                ?: throw BranchCannotFastForwardException("\"${branch.simpleName}\" has no upstream branch configured")

            val remoteConfig = git.remoteList().call().firstOrNull { it.name == tracking.remote }
                ?: throw BranchCannotFastForwardException("Remote \"${tracking.remote}\" not found")

            handleTransportGitAction(repositoryPath) {
                git
                    .fetch()
                    .setRemote(remoteConfig.name)
                    .setRefSpecs(remoteConfig.fetchRefSpecs)
                    .setTransportConfigCallback { handleTransport(it) }
                    .setCredentialsProvider(CredentialsProvider.getDefault())
                    .call()
            }

            val repository = git.repository
            val localRefName = "${Constants.R_HEADS}${branch.simpleName}"
            val remoteRefName = "${Constants.R_REMOTES}${tracking.remote}/${tracking.branch}"

            val localId = repository.resolve(localRefName)
                ?: throw BranchCannotFastForwardException("Local branch \"${branch.simpleName}\" not found")
            val remoteId = repository.resolve(remoteRefName)
                ?: throw BranchCannotFastForwardException("Remote branch \"${tracking.remote}/${tracking.branch}\" not found")

            RevWalk(repository).use { walk ->
                val localCommit = walk.parseCommit(localId)
                val remoteCommit = walk.parseCommit(remoteId)

                when {
                    // Already up to date (or the local branch is ahead of the remote)
                    walk.isMergedInto(remoteCommit, localCommit) -> false

                    walk.isMergedInto(localCommit, remoteCommit) -> {
                        val update = repository.updateRef(localRefName)
                        update.setNewObjectId(remoteId)
                        update.setExpectedOldObjectId(localId)
                        update.setRefLogMessage("pull: fast-forward", false)

                        val result = update.update(walk)
                        if (result != RefUpdate.Result.FAST_FORWARD && result != RefUpdate.Result.FORCED) {
                            throw BranchCannotFastForwardException("Could not update \"${branch.simpleName}\": $result")
                        }

                        true
                    }

                    else -> throw BranchCannotFastForwardException(
                        "\"${branch.simpleName}\" and \"${tracking.remote}/${tracking.branch}\" have diverged. " +
                                "Checkout the branch and pull to merge or rebase."
                    )
                }
            }
        }
}
