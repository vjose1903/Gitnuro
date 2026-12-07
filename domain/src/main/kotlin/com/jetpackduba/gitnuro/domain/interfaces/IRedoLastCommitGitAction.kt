package com.jetpackduba.gitnuro.domain.interfaces

import com.jetpackduba.gitnuro.domain.errors.Either
import com.jetpackduba.gitnuro.domain.errors.GitError

interface IRedoLastCommitGitAction {
    /**
     * Moves HEAD forward to ORIG_HEAD (soft reset) only when ORIG_HEAD is a descendant of HEAD, which is the case
     * right after undoing a commit. Returns false when there is nothing that can be safely redone.
     */
    suspend operator fun invoke(repositoryPath: String): Either<Boolean, GitError>
}
