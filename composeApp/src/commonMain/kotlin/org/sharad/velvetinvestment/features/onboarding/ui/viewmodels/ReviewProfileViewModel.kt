package org.sharad.velvetinvestment.features.onboarding.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.toUpperCase
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.sharad.velvetinvestment.features.onboarding.domain.model.FetchedAddress
import org.sharad.velvetinvestment.features.onboarding.domain.model.Gender
import org.sharad.velvetinvestment.features.onboarding.domain.model.GeoLocation
import org.sharad.velvetinvestment.features.onboarding.domain.model.IncomeSlab
import org.sharad.velvetinvestment.features.onboarding.domain.model.InvestorProfile
import org.sharad.velvetinvestment.features.onboarding.domain.model.MaritalStatus
import org.sharad.velvetinvestment.features.onboarding.domain.model.Occupation
import org.sharad.velvetinvestment.features.onboarding.domain.model.SourceOfFund
import org.sharad.velvetinvestment.features.onboarding.domain.usecases.FetchAddressUseCase
import org.sharad.velvetinvestment.features.onboarding.domain.usecases.GetCityByPincodeUseCase
import org.sharad.velvetinvestment.features.onboarding.domain.usecases.GetKycFormStatusUseCase
import org.sharad.velvetinvestment.features.onboarding.domain.usecases.SubmitInvestorProfileUseCase
import org.sharad.velvetinvestment.features.onboarding.ui.OnboardingInput
import org.sharad.velvetinvestment.utils.location.GeoCoordinates
import org.sharad.velvetinvestment.utils.location.LocationProvider
import org.sharad.velvetinvestment.utils.location.LocationResult
import org.sharad.velvetinvestment.utils.SnackBarController
import org.sharad.velvetinvestment.utils.isoUtcToIsoDate
import org.sharad.velvetinvestment.utils.networking.NetworkResponse
import org.sharad.velvetinvestment.utils.trimDoubleTo
import org.sharad.velvetinvestment.shared.domain.usecase.GetUserDataUseCase

/**
 * Falls back to these when permission is held but the device still cannot produce a fix: the API
 * rejects a profile without a geo stamp, so a permitted submission must always carry one.
 */
private val DEFAULT_COORDINATES = GeoCoordinates(latitude = 28.5355, longitude = 77.3910)

/** One initial attempt plus two retries before giving up on the device and using the default. */
private const val LOCATION_ATTEMPTS = 3

data class ReviewProfileUiState(
    val fullName: String = "",
    val email: String = "",
    val dob: String = "",
    val gender: Gender? = null,
    val address: String = "",
    val pincode: String = "",
    val city: String = "",
    val maritalStatus: MaritalStatus? = null,
    val fatherName: String = "",
    val spouseName: String = "",
    val placeOfBirth: String = "",
    val occupation: Occupation? = null,
    val sourceOfFund: SourceOfFund? = null,
    /** Digits only — the user enters an amount and the slab is derived from it. */
    val annualIncome: String = "",
    val isPepConfirmed: Boolean = true,
    val isResidentConfirmed: Boolean = true,
    val isLoading: Boolean = false,
    /**
     * Covers the initial reads that prefill the form, `GET /user/` and `GET /user/fetch-address`,
     * which run together; the whole screen is a loader until both have answered.
     */
    val isScreenLoading: Boolean = true,
    val showError: Boolean = false,
    val error: String = "",
    /** True while the fix that precedes the submit call is being taken. */
    val isFetchingLocation: Boolean = false,
    /** True while the city for a complete pincode is looked up; the city field and submit wait. */
    val isFetchingCity: Boolean = false,
    /**
     * True once the email OTP has been verified: the address is then settled, so the field is
     * neither shown nor editable. Every other prefilled value stays editable here.
     */
    val isEmailLocked: Boolean = false
) {
    /** Null until the field holds a usable amount; this is what the request is built from. */
    val annualIncomeSlab: IncomeSlab?
        get() = annualIncome.toLongOrNull()?.takeIf { it >= 0 }?.let(IncomeSlab::forAmount)

    val canSubmit: Boolean
        get() = isPepConfirmed &&
                isResidentConfirmed &&
                OnboardingInput.isFilled(fullName) &&
                OnboardingInput.isValidEmail(email) &&
                OnboardingInput.isValidIsoDate(dob) &&
                gender != null &&
                OnboardingInput.isFilled(address) &&
                OnboardingInput.isValidPincode(pincode) &&
                OnboardingInput.isFilled(city) &&
                maritalStatus != null &&
                OnboardingInput.isFilled(fatherName) &&
                OnboardingInput.isFilled(placeOfBirth) &&
                occupation != null &&
                sourceOfFund != null &&
                annualIncomeSlab != null
}

sealed interface ReviewProfileEvent {
    /** Retries the initial profile read after it failed. */
    data object OnRetryLoad : ReviewProfileEvent

    data class OnFullNameChange(val value: String) : ReviewProfileEvent
    data class OnEmailChange(val value: String) : ReviewProfileEvent
    data class OnDobChange(val value: String) : ReviewProfileEvent
    data class OnGenderChange(val value: Gender) : ReviewProfileEvent
    data class OnAddressChange(val value: String) : ReviewProfileEvent
    data class OnPincodeChange(val value: String) : ReviewProfileEvent
    data class OnCityChange(val value: String) : ReviewProfileEvent
    data class OnMaritalStatusChange(val value: MaritalStatus) : ReviewProfileEvent
    data class OnFatherNameChange(val value: String) : ReviewProfileEvent
    data class OnSpouseNameChange(val value: String) : ReviewProfileEvent
    data class OnPlaceOfBirthChange(val value: String) : ReviewProfileEvent
    data class OnOccupationChange(val value: Occupation) : ReviewProfileEvent
    data class OnSourceOfFundChange(val value: SourceOfFund) : ReviewProfileEvent
    data class OnAnnualIncomeChange(val value: String) : ReviewProfileEvent
    data class OnPepConfirmChange(val isChecked: Boolean) : ReviewProfileEvent
    data class OnResidentConfirmChange(val isChecked: Boolean) : ReviewProfileEvent

    /**
     * Reports the outcome of the permission prompt the screen raises when the user taps submit.
     * There is no separate proceed event: the answer is what starts the submission.
     */
    data class OnLocationPermissionResult(val granted: Boolean) : ReviewProfileEvent

    /**
     * Raised once the user comes back from the eSign web view. Whether the document was actually
     * signed is only knowable from the KYC form status, so the return reads it.
     */
    data object OnESignReturned : ReviewProfileEvent
    data object OnBackClicked : ReviewProfileEvent
}

sealed interface ReviewProfileEffect {
    data class OpenESignWebView(val url: String) : ReviewProfileEffect

    /**
     * Profile saved and the KYC form has nothing left to sign — onboarding can move on: to the
     * bank on the verified-PAN branch, to the main app on the KYC branch.
     */
    data object ProfileCompleted : ReviewProfileEffect
    data object NavigateBack : ReviewProfileEffect
}

class ReviewProfileViewModel(
    private val submitInvestorProfile: SubmitInvestorProfileUseCase,
    private val getKycFormStatus: GetKycFormStatusUseCase,
    private val locationProvider: LocationProvider,
    private val getUserData: GetUserDataUseCase,
    private val getCityByPincode: GetCityByPincodeUseCase,
    private val fetchAddress: FetchAddressUseCase
) : ViewModel() {
    private val _uiState = MutableStateFlow(ReviewProfileUiState())
    val uiState = _uiState.asStateFlow()

    private val _effect = Channel<ReviewProfileEffect>()
    val effect = _effect.receiveAsFlow()

    /** The running city lookup, cancelled when the pincode it was for is edited. */
    private var cityLookupJob: Job? = null

    init {
        loadUserData()
    }

    /**
     * Nothing on the form is usable until this lands, so the whole screen is a loader until it
     * does. Anything the backend does not have yet arrives blank and is typed in here.
     *
     * The address lookup runs alongside and is held to the same loader, but it is optional: when
     * it fails the form still opens, with a snackbar and the address fields left to the user.
     */
    private fun loadUserData() {
        viewModelScope.launch {
            update { it.copy(isScreenLoading = true, showError = false, error = "") }

            val addressRequest = async { fetchAddress() }
            val result = getUserData()
            val addressResult = addressRequest.await()

            when (result) {
                is NetworkResponse.Error -> update {
                    it.copy(
                        isScreenLoading = false,
                        showError = true,
                        error = result.error.message
                    )
                }

                is NetworkResponse.Success -> {
                    val user = result.data
                    update {
                        it.copy(
                            isScreenLoading = false,
                            showError = false,
                            error = "",
                            fullName = user.name.toUpperCase(Locale.current),
                            // The API states the date of birth as a UTC timestamp; the form and
                            // the submit payload both want a plain `yyyy-MM-dd`.
                            dob = user.dob.isoUtcToIsoDate(),
                            email = user.email,
                            // A verified email is settled: the field is then neither shown nor
                            // editable.
                            isEmailLocked = user.onboarding.isEmailVerified &&
                                    user.email.isNotBlank()
                        )
                    }

                    when (addressResult) {
                        is NetworkResponse.Success -> addressResult.data?.let(::prefillAddress)
                        is NetworkResponse.Error ->
                            SnackBarController.showError("Failed to load address info")
                    }
                }
            }
        }
    }

    /**
     * Fills in whatever the lookup returned. The pincode is set directly rather than through
     * [onPincodeChange], so the city lookup only runs when the response did not include a city.
     */
    private fun prefillAddress(fetched: FetchedAddress) {
        val address = OnboardingInput.sanitizeText(fetched.address, 200).toUpperCase(Locale.current)
        val pincode = OnboardingInput.sanitizeDigits(fetched.pincode, OnboardingInput.PINCODE_LENGTH)
            .takeIf(OnboardingInput::isValidPincode)
            .orEmpty()
        val city = OnboardingInput.sanitizeName(fetched.city).trim().toUpperCase(Locale.current)

        update {
            it.copy(
                address = address.ifBlank { it.address },
                pincode = pincode.ifBlank { it.pincode },
                city = city.ifBlank { it.city }
            )
        }

        if (pincode.isNotEmpty() && city.isEmpty()) lookUpCity(pincode)
    }

    fun handleEvent(event: ReviewProfileEvent) {
        when (event) {
            is ReviewProfileEvent.OnFullNameChange ->
                update { it.copy(fullName = OnboardingInput.sanitizeName(event.value)) }

            is ReviewProfileEvent.OnEmailChange -> {
                if (_uiState.value.isEmailLocked) return
                update { it.copy(email = OnboardingInput.sanitizeEmail(event.value)) }
            }

            // Always `yyyy-MM-dd` from the date picker; the field itself is read-only.
            is ReviewProfileEvent.OnDobChange -> update { it.copy(dob = event.value) }
            is ReviewProfileEvent.OnGenderChange -> update { it.copy(gender = event.value) }
            is ReviewProfileEvent.OnAddressChange ->
                update { it.copy(address = OnboardingInput.sanitizeText(event.value, 200)) }

            is ReviewProfileEvent.OnPincodeChange -> onPincodeChange(event.value)

            is ReviewProfileEvent.OnCityChange ->
                update { it.copy(city = OnboardingInput.sanitizeName(event.value)) }

            is ReviewProfileEvent.OnMaritalStatusChange -> {
                update { it.copy(maritalStatus = event.value) }
                if (event.value == MaritalStatus.UNMARRIED){
                    update { it.copy(spouseName = "") }
                }
            }

            is ReviewProfileEvent.OnFatherNameChange ->
                update { it.copy(fatherName = OnboardingInput.sanitizeName(event.value)) }

            is ReviewProfileEvent.OnPlaceOfBirthChange ->
                update { it.copy(placeOfBirth = OnboardingInput.sanitizeName(event.value)) }

            is ReviewProfileEvent.OnOccupationChange ->
                update { it.copy(occupation = event.value) }

            is ReviewProfileEvent.OnSourceOfFundChange ->
                update { it.copy(sourceOfFund = event.value) }

            is ReviewProfileEvent.OnAnnualIncomeChange -> update {
                it.copy(
                    annualIncome = OnboardingInput.sanitizeDigits(
                        event.value,
                        OnboardingInput.ANNUAL_INCOME_MAX_DIGITS
                    )
                )
            }

            is ReviewProfileEvent.OnPepConfirmChange ->
                update { it.copy(isPepConfirmed = event.isChecked) }

            is ReviewProfileEvent.OnResidentConfirmChange ->
                update { it.copy(isResidentConfirmed = event.isChecked) }

            is ReviewProfileEvent.OnLocationPermissionResult ->
                onSubmit(isPermissionGranted = event.granted)

            ReviewProfileEvent.OnRetryLoad -> loadUserData()
            ReviewProfileEvent.OnESignReturned -> onESignReturned()
            is ReviewProfileEvent.OnSpouseNameChange -> {
                update { it.copy(spouseName = OnboardingInput.sanitizeName(event.value)) }
            }

            ReviewProfileEvent.OnBackClicked -> {
                viewModelScope.launch { _effect.send(ReviewProfileEffect.NavigateBack) }
            }
        }
    }

    /**
     * A complete pincode looks its city up and fills it in. Any edit to the pincode drops a lookup
     * still running for the old one, so a stale answer never lands in the city field.
     */
    private fun onPincodeChange(value: String) {
        val previous = _uiState.value.pincode
        val pincode = OnboardingInput.sanitizeDigits(value, OnboardingInput.PINCODE_LENGTH)
        if (pincode == previous) return

        cityLookupJob?.cancel()
        update { it.copy(pincode = pincode, isFetchingCity = false) }

        if (!OnboardingInput.isValidPincode(pincode)) return

        lookUpCity(pincode)
    }

    private fun lookUpCity(pincode: String) {
        cityLookupJob?.cancel()
        cityLookupJob = viewModelScope.launch {
            update { it.copy(isFetchingCity = true) }

            when (val result = getCityByPincode(pincode)) {
                is NetworkResponse.Success -> update {
                    it.copy(
                        isFetchingCity = false,
                        city = OnboardingInput.sanitizeName(result.data).toUpperCase(Locale.current)
                    )
                }

                // The city stays as it was and can still be typed in by hand.
                is NetworkResponse.Error -> {
                    update { it.copy(isFetchingCity = false) }
                    SnackBarController.showError(result.error.message)
                }
            }
        }
    }

    /**
     * The KYC stamp is taken as part of the submission rather than as its own step, so the fix is
     * always current and the user only presses one button. Permission is not optional — without
     * it the submission does not happen at all — but a device that cannot produce a fix despite
     * having permission must not block onboarding, hence the fallback to [DEFAULT_COORDINATES].
     */
    private fun onSubmit(isPermissionGranted: Boolean) {
        val state = _uiState.value
        if (state.isLoading || state.isFetchingLocation || state.isFetchingCity || !state.canSubmit) return

        if (!isPermissionGranted) {
            viewModelScope.launch {
                SnackBarController.showError(
                    "Location permission is needed to complete your profile. " +
                            "You can enable it in your device settings."
                )
            }
            return
        }

        viewModelScope.launch { submitProfile(resolveCoordinates()) }
    }

    /**
     * Only reached with permission in hand. A fix can still fail for transient reasons — a cold
     * radio, a provider that reports nothing on the first pass — so a failure is retried before
     * falling back. Anything that will not change between attempts falls back immediately.
     */
    private suspend fun resolveCoordinates(): GeoCoordinates {
        update { it.copy(isFetchingLocation = true) }
        try {
            repeat(LOCATION_ATTEMPTS) {
                when (val result = locationProvider.getCurrentLocation()) {
                    is LocationResult.Success -> return result.coordinates

                    LocationResult.PermissionDenied,
                    LocationResult.LocationDisabled -> return DEFAULT_COORDINATES

                    is LocationResult.Failed -> Unit
                }
            }
            return DEFAULT_COORDINATES
        } finally {
            update { it.copy(isFetchingLocation = false) }
        }
    }

    private suspend fun submitProfile(coordinates: GeoCoordinates) {
        val state = _uiState.value
        update { it.copy(isLoading = true) }

        when (val result = submitInvestorProfile(state.toInvestorProfile(coordinates))) {
            is NetworkResponse.Error -> {
                update { it.copy(isLoading = false) }
                SnackBarController.showError(result.error.message)
            }

            // The submit answer carries the eSign link whenever the KYC form is left to sign.
            // Without a link, the form must already be submitted. With no form at all, as on the
            // verified-PAN branch, there is nothing to sign.
            is NetworkResponse.Success -> {
                update { it.copy(isLoading = false) }
                val submission = result.data
                val esignUrl = submission.esignUrl
                when {
                    !esignUrl.isNullOrBlank() ->
                        _effect.send(ReviewProfileEffect.OpenESignWebView(esignUrl))

                    !submission.hasKycForm || submission.isKycFormSubmitted -> completeProfile()

                    else -> SnackBarController.showError(
                        "Some of your data is missing. Please try again later."
                    )
                }
            }
        }
    }

    private suspend fun completeProfile() {
        _effect.send(ReviewProfileEffect.ProfileCompleted)
    }

    private fun onESignReturned() {
        if (_uiState.value.isLoading) return

        viewModelScope.launch {
            update { it.copy(isLoading = true) }
            checkESignSigned()
        }
    }

    /**
     * Only after the web view: a successful eSign, or no link left to sign, means the document
     * has been signed and the link consumed.
     */
    private suspend fun checkESignSigned() {
        when (val statusResult = getKycFormStatus()) {
            // KYC_FORM_NOT_FOUND included: it is surfaced like any other error for now.
            is NetworkResponse.Error -> {
                update { it.copy(isLoading = false) }
                SnackBarController.showError(statusResult.error.message)
            }

            is NetworkResponse.Success -> {
                update { it.copy(isLoading = false) }

                val status = statusResult.data
                val esignUrl = status.esignUrl

                if (status.isESignSuccessful || esignUrl.isNullOrBlank()) {
                    completeProfile()
                } else {
                    SnackBarController.showError(
                        "Your eSign is not complete yet. Please finish signing to continue."
                    )
                }
            }
        }
    }

    /** Only called once [ReviewProfileUiState.canSubmit] holds and a fix has been resolved. */
    private fun ReviewProfileUiState.toInvestorProfile(
        coordinates: GeoCoordinates
    ) = InvestorProfile(
        email = email.trim(),
        fullName = fullName.trim(),
        dob = dob.trim(),
        gender = gender?.name?.lowercase().orEmpty(),
        address = address.trim(),
        pincode = pincode.trim(),
        city = city.trim(),
        maritalStatus = maritalStatus?.name?.lowercase().orEmpty(),
        fatherName = fatherName.trim(),
        spouseName = spouseName.trim(),
        placeOfBirth = placeOfBirth.trim(),
        occupation = occupation?.apiValue.orEmpty(),
        sourceOfFund = sourceOfFund?.apiValue.orEmpty(),
        // The API still speaks in slabs; the typed amount is only ever a means to pick one.
        incomeSlab = annualIncomeSlab?.apiValue.orEmpty(),
        pepConfirmed = isPepConfirmed,
        residencyConfirmed = isResidentConfirmed,
        geoLocation = GeoLocation(
            latitude = coordinates.latitude.trimDoubleTo(2),
            longitude = coordinates.longitude.trimDoubleTo(2)
        )
    )

    private inline fun update(block: (ReviewProfileUiState) -> ReviewProfileUiState) {
        _uiState.update(block)
    }
}
