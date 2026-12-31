package com.shibma.island

import com.shibma.island.notifications.OtpDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpDetectorTest {

    @Test
    fun extractsSixDigitOtp() {
        assertEquals("482913", OtpDetector.extractOtp("Bank Alert", "Your OTP code is 482913. Do not share."))
    }

    @Test
    fun extractsFourDigitPinAndHyphenatedCode() {
        assertEquals("7391", OtpDetector.extractOtp("Verify", "Use verification code 7391 to login"))
        assertEquals("123456", OtpDetector.extractOtp("Security", "Enter 123-456 as your 2FA code"))
    }

    @Test
    fun ignoresPricesYearsAndNonOtpMessages() {
        assertNull(OtpDetector.extractOtp("Order Confirmed", "Paid ₹1499 for order #123456"))
        assertNull(OtpDetector.extractOtp("Calendar", "Annual meetup scheduled for 2026"))
        assertNull(OtpDetector.extractOtp("Chat", "Call me back at 9876543210"))
    }

    @Test
    fun ignoresCurrencyNearKeyword() {
        assertNull(OtpDetector.extractOtp("Verify Payment", "Confirm ₹2500 charge on your card"))
        assertNull(OtpDetector.extractOtp("Verify", "Amount 4829.13 is your security balance"))
    }
}
