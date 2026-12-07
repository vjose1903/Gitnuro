package com.jetpackduba.gitnuro.domain.usecases

import com.jetpackduba.gitnuro.domain.UseCaseExecutor
import com.jetpackduba.gitnuro.domain.errors.Either
import com.jetpackduba.gitnuro.domain.interfaces.IPullLocalBranchGitAction
import com.jetpackduba.gitnuro.domain.models.Branch
import com.jetpackduba.gitnuro.domain.models.TaskType
import com.jetpackduba.gitnuro.domain.models.positiveNotification
import javax.inject.Inject

class PullLocalBranchUseCase @Inject constructor(
    private val useCaseExecutor: UseCaseExecutor,
    private val pullLocalBranchGitAction: IPullLocalBranchGitAction,
) {
    operator fun invoke(branch: Branch) = useCaseExecutor.executeLaunch(
        taskType = TaskType.Pull(null),
        refreshEvenIfFailed = true,
        dataToRefresh = arrayOf(DataToRefresh.LOG, DataToRefresh.BRANCHES, DataToRefresh.TAGS),
    ) { repositoryPath ->
        val result = pullLocalBranchGitAction(repositoryPath, branch)

        if (result is Either.Ok) {
            if (result.value) {
                positiveNotification("${branch.simpleName} updated")
            } else {
                positiveNotification("${branch.simpleName} is already up to date")
            }
        }

        result
    }
}
