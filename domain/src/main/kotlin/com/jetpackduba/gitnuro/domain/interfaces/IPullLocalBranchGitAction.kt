package com.jetpackduba.gitnuro.domain.interfaces

import com.jetpackduba.gitnuro.domain.errors.Either
import com.jetpackduba.gitnuro.domain.errors.GitError
import com.jetpackduba.gitnuro.domain.models.Branch

/**
 * Fetches the upstream of [branch] and fast-forwards it, without needing it to be checked out.
 * Returns true if the branch was moved, false if it was already up to date.
 */
interface IPullLocalBranchGitAction {
    suspend operator fun invoke(repositoryPath: String, branch: Branch): Either<Boolean, GitError>
}
