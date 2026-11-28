package pianoanchor.feature.onboarding

/** Answers the name step the way a learner does: types [name] and taps Next. */
internal fun OnboardingViewModel.nameAndStart(name: String = "Ann") {
    setName(name)
    confirmName()
}
