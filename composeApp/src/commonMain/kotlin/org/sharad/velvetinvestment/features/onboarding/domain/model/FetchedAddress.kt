package org.sharad.velvetinvestment.features.onboarding.domain.model

/**
 * An address on record for the user's mobile number, used to prefill the profile form. Any part
 * the provider did not send is blank, and the form leaves that field for the user to type.
 */
data class FetchedAddress(
    /** `addressLine1` and `addressLine2` joined, skipping whichever is missing. */
    val address: String,
    val pincode: String,
    val city: String
)
