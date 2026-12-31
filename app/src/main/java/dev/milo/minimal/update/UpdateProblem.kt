package dev.milo.minimal.update

/** Why there is no update to install. */
enum class UpdateProblem {
    OFFLINE,
    TIMEOUT,
    NO_RELEASE,
    RATE_LIMIT,
    SERVER,
    BAD_ANSWER,
    NO_APK,
    CUT_OFF,
    NOT_SAVED,
    UNREADABLE_APK,
    WRONG_PACKAGE,
    NO_CERTIFICATE,
    WRONG_CERTIFICATE,
    NOT_NEWER,
    NO_INSTALLER,
}

class UpdateException(val problem: UpdateProblem, cause: Throwable? = null) : Exception(problem.name, cause)
