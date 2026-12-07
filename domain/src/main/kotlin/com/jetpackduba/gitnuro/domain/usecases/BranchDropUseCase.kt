package com.jetpackduba.gitnuro.domain.usecases

import com.jetpackduba.gitnuro.domain.UseCaseExecutor
import com.jetpackduba.gitnuro.domain.errors.bind
import com.jetpackduba.gitnuro.domain.errors.okOrNull
import com.jetpackduba.gitnuro.domain.interfaces.ICheckoutBranchGitAction
import com.jetpackduba.gitnuro.domain.interfaces.IFastForwardBranchGitAction
import com.jetpackduba.gitnuro.domain.interfaces.IMergeBranchGitAction
import com.jetpackduba.gitnuro.domain.interfaces.IRebaseBranchGitAction
import com.jetpackduba.gitnuro.domain.models.Branch
import com.jetpackduba.gitnuro.domain.models.TaskType
import com.jetpackduba.gitnuro.domain.services.GlobalSettingsService
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Actions offered when a branch is dragged and dropped over another one in the side panel.
 * Like in GitKraken, branches that are not checked out are checked out automatically when required.
 */
class BranchDropUseCase @Inject constructor(
    private val useCaseExecutor: UseCaseExecutor,
    private val fastForwardBranchGitAction: IFastForwardBranchGitAction,
    private val checkoutBranchGitAction: ICheckoutBranchGitAction,
    private val mergeBranchGitAction: IMergeBranchGitAction,
    private val rebaseBranchGitAction: IRebaseBranchGitAction,
    private val globalSettingsService: GlobalSettingsService,
) {
    suspend fun canFastForward(target: Branch, source: Branch): Boolean {
        return useCaseExecutor.execute { repositoryPath ->
            fastForwardBranchGitAction.canFastForward(repositoryPath, target, source)
        }.okOrNull() ?: false
    }

    fun fastForward(target: Branch, source: Branch, isTargetCurrent: Boolean) {
        useCaseExecutor.executeLaunch(
            taskType = TaskType.MergeBranch,
            refreshEvenIfFailed = true,
            dataToRefresh = arrayOf(DataToRefresh.ALL),
        ) { repositoryPath ->
            fastForwardBranchGitAction(repositoryPath, target, source, isTargetCurrent)
        }
    }

    /** Merges [source] into [target], checking out [target] first. */
    fun merge(target: Branch, source: Branch) {
        useCaseExecutor.executeLaunch(
            taskType = TaskType.MergeBranch,
            refreshEvenIfFailed = true,
            dataToRefresh = arrayOf(DataToRefresh.ALL),
        ) { repositoryPath ->
            val fastForwardMerge = globalSettingsService.fastForwardMerge.first()

            checkoutBranchGitAction(repositoryPath, target).bind()
            mergeBranchGitAction(repositoryPath, source, fastForwardMerge)
        }
    }

    /** Rebases [source] onto [target], checking out [source] first. */
    fun rebase(source: Branch, target: Branch, isSourceCurrent: Boolean) {
        useCaseExecutor.executeLaunch(
            taskType = TaskType.RebaseBranch,
            refreshEvenIfFailed = true,
            dataToRefresh = arrayOf(DataToRefresh.ALL),
        ) { repositoryPath ->
            if (!isSourceCurrent) {
                checkoutBranchGitAction(repositoryPath, source).bind()
            }

            rebaseBranchGitAction(repositoryPath, target)
        }
    }
}
