package com.example

import com.example.domain.ManufacturerCompat
import com.example.domain.PhoneBrand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManufacturerCompatTest {

    @Test
    fun detectsXiaomiRedmiPocoBrandsCorrectly() {
        assertEquals(PhoneBrand.XIAOMI, PhoneBrand.detect("Xiaomi", "Xiaomi"))
        assertEquals(PhoneBrand.XIAOMI, PhoneBrand.detect("Redmi", "Redmi Note"))
        assertEquals(PhoneBrand.XIAOMI, PhoneBrand.detect("POCO", "POCO F5"))
    }

    @Test
    fun detectsSamsungBrandCorrectly() {
        assertEquals(PhoneBrand.SAMSUNG, PhoneBrand.detect("samsung", "samsung"))
        assertEquals(PhoneBrand.SAMSUNG, PhoneBrand.detect("SAMSUNG", "Galaxy S24"))
    }

    @Test
    fun detectsOppoRealmeOnePlusBrandsCorrectly() {
        assertEquals(PhoneBrand.ONEPLUS, PhoneBrand.detect("OnePlus", "OnePlus11"))
        assertEquals(PhoneBrand.OPPO, PhoneBrand.detect("OPPO", "Find X"))
        assertEquals(PhoneBrand.OPPO, PhoneBrand.detect("realme", "GT Neo"))
    }

    @Test
    fun detectsVivoHuaweiHonorGoogleBrandsCorrectly() {
        assertEquals(PhoneBrand.VIVO, PhoneBrand.detect("vivo", "vivo X90"))
        assertEquals(PhoneBrand.VIVO, PhoneBrand.detect("iQOO", "iQOO Neo"))
        assertEquals(PhoneBrand.HUAWEI, PhoneBrand.detect("HUAWEI", "P60"))
        assertEquals(PhoneBrand.HONOR, PhoneBrand.detect("HONOR", "Magic 6"))
        assertEquals(PhoneBrand.HONOR, PhoneBrand.detect("hihonor", "HONOR 90"))
        assertEquals(PhoneBrand.GOOGLE, PhoneBrand.detect("Google", "Pixel 8"))
        assertEquals(PhoneBrand.GENERIC, PhoneBrand.detect("Motorola", "Edge"))
    }

    @Test
    fun everyBrandReturnsActionableStepByStepGuide() {
        for (brand in PhoneBrand.entries) {
            val guide = ManufacturerCompat.getGuide(brand)
            assertNotNull(guide)
            assertTrue(guide.title.isNotBlank())
            assertTrue(guide.summary.isNotBlank())
            assertTrue(guide.actionButtonLabel.isNotBlank())
            assertFalse(guide.steps.isEmpty())
            assertTrue(guide.steps.size >= 3)
        }
    }

    @Test
    fun deviceInfoContainsReadableLabels() {
        val info = ManufacturerCompat.getDeviceInfo()
        assertNotNull(info)
        assertTrue(info.manufacturer.isNotBlank())
        assertTrue(info.brandLabel.isNotBlank())
        assertTrue(info.androidVersion.isNotBlank())
    }
}
