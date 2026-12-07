package com.jetpackduba.gitnuro.domain.usecases

import com.jetpackduba.gitnuro.domain.UseCaseExecutor
import com.jetpackduba.gitnuro.domain.errors.Either
import com.jetpackduba.gitnuro.domain.interfaces.IRedoLastCommitGitAction
import com.jetpackduba.gitnuro.domain.models.TaskType
import com.jetpackduba.gitnuro.domain.models.positiveNotification
import javax.inject.Inject

class RedoLastCommitUseCase @Inject constructor(
    private val useCaseExecutor: UseCaseExecutor,
    private val redoLastCommitGitAction: IRedoLastCommitGitAction,
) {
    operator fun invoke() = useCaseExecutor.executeLaunch(
        taskType = TaskType.ResetToCommit,
        dataToRefresh = arrayOf(DataToRefresh.ALL),
    ) { repositoryPath ->
        val result = redoLastCommitGitAction(repositoryPath)

        if (result is Either.Ok) {
            positiveNotification(if (result.value) "Commit restored" else "Nothing to redo")
        }

        result
    }
}
