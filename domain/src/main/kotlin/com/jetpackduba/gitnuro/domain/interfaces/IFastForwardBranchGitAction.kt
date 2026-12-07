package com.jetpackduba.gitnuro.domain.interfaces

import com.jetpackduba.gitnuro.domain.errors.Either
import com.jetpackduba.gitnuro.domain.errors.GitError
import com.jetpackduba.gitnuro.domain.models.Branch

interface IFastForwardBranchGitAction {
    /**
     * @return true if [target] is strictly behind [source] and can be fast-forwarded to it.
     */
    suspend fun canFastForward(repositoryPath: String, target: Branch, source: Branch): Either<Boolean, GitError>

    /**
     * Fast-forwards [target] to [source]. If [target] is the checked out branch the working tree is updated too.
     */
    suspend operator fun invoke(
        repositoryPath: String,
        target: Branch,
        source: Branch,
        isTargetCurrent: Boolean,
    ): Either<Unit, GitError>
}
