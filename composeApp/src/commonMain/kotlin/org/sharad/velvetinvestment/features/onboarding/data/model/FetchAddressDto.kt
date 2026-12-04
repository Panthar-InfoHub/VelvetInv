package org.sharad.velvetinvestment.features.onboarding.data.model

import kotlinx.serialization.Serializable
import org.sharad.velvetinvestment.features.onboarding.domain.model.FetchedAddress

/**
 * `GET /user/fetch-address` — addresses on record for the user's mobile number. The provider's
 * own answer is nested inside ours, so the list sits two `data` levels down. Every field is
 * optional: any of it can be missing, and none of it is required to show the form.
 */
@Serializable
data class FetchAddressResponseDto(
    val code: Int? = null,
    val success: Boolean = false,
    val message: String? = null,
    val data: FetchAddressProviderDto? = null
)

@Serializable
data class FetchAddressProviderDto(
    val decentroTxnId: String? = null,
    val status: String? = null,
    val responseCode: String? = null,
    val message: String? = null,
    val data: FetchAddressListDto? = null
)

@Serializable
data class FetchAddressListDto(
    val addresses: List<FetchedAddressDto?>? = null
)

@Serializable
data class FetchedAddressDto(
    val id: String? = null,
    val addressLine1: String? = null,
    val addressLine2: String? = null,
    val email: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val city: String? = null,
    val state: String? = null,
    val pincode: String? = null,
    val country: String? = null,
    val countryCode: String? = null,
    val stateCode: String? = null,
    val isdCode: String? = null,
    val isPrimary: Boolean? = null,
    val lastDeliveryAt: String? = null
)

/**
 * The primary address, or the first one, among those with something usable in them. Null when
 * there is none, which is not an error: there is simply nothing to prefill.
 */
fun FetchAddressResponseDto.toDomain(): FetchedAddress? {
    val candidates = data?.data?.addresses.orEmpty()
        .filterNotNull()
        .mapNotNull { dto -> dto.toDomain()?.let { (dto.isPrimary == true) to it } }

    return (candidates.firstOrNull { (isPrimary, _) -> isPrimary } ?: candidates.firstOrNull())
        ?.second
}

private fun FetchedAddressDto.toDomain(): FetchedAddress? {
    val address = listOf(addressLine1, addressLine2)
        .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
        .joinToString(", ")
    val pincode = pincode?.trim().orEmpty()
    val city = city?.trim().orEmpty()

    if (address.isEmpty() && pincode.isEmpty() && city.isEmpty()) return null
    return FetchedAddress(address = address, pincode = pincode, city = city)
}
