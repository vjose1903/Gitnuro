package com.jetpackduba.gitnuro.domain.interfaces

import com.jetpackduba.gitnuro.domain.errors.Either
import com.jetpackduba.gitnuro.domain.errors.GitError

interface IUndoLastCommitGitAction {
    /**
     * Soft-resets HEAD to its first parent, keeping every change staged.
     * Returns false when HEAD has no parent to go back to.
     */
    suspend operator fun invoke(repositoryPath: String): Either<Boolean, GitError>
}
