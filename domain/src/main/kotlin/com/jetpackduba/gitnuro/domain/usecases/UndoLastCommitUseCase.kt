package com.jetpackduba.gitnuro.domain.usecases

import com.jetpackduba.gitnuro.domain.UseCaseExecutor
import com.jetpackduba.gitnuro.domain.errors.Either
import com.jetpackduba.gitnuro.domain.interfaces.IUndoLastCommitGitAction
import com.jetpackduba.gitnuro.domain.models.TaskType
import com.jetpackduba.gitnuro.domain.models.positiveNotification
import javax.inject.Inject

class UndoLastCommitUseCase @Inject constructor(
    private val useCaseExecutor: UseCaseExecutor,
    private val undoLastCommitGitAction: IUndoLastCommitGitAction,
) {
    operator fun invoke() = useCaseExecutor.executeLaunch(
        taskType = TaskType.ResetToCommit,
        dataToRefresh = arrayOf(DataToRefresh.ALL),
    ) { repositoryPath ->
        val result = undoLastCommitGitAction(repositoryPath)

        if (result is Either.Ok && result.value) {
            positiveNotification("Last commit undone, its changes are staged")
        }

        result
    }
}
