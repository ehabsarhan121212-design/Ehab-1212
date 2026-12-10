package com.example

import com.example.model.AppLanguage
import com.example.model.DevicePlatform
import com.example.model.PlanTier
import com.example.model.RuleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun desktopAndCloudEnumParsingMatches() {
        assertEquals(RuleType.FILENAME_KEYWORDS, RuleType.fromDesktopOrEnum("كلمات مفتاحية في الاسم"))
        assertEquals(RuleType.FILE_EXTENSIONS, RuleType.fromDesktopOrEnum("امتدادات الملفات"))
        assertEquals(RuleType.PATH_FRAGMENT, RuleType.fromDesktopOrEnum("جزء من المسار"))
        assertEquals(RuleType.FILE_EXTENSIONS, RuleType.fromDesktopOrEnum("FILE_EXTENSIONS"))
        assertNull(RuleType.fromDesktopOrEnum("UNKNOWN_TYPE"))

        assertEquals(PlanTier.PRO_ANNUAL, PlanTier.safeParse("PRO_ANNUAL"))
        assertEquals(PlanTier.FREE, PlanTier.safeParse("INVALID"))
        assertEquals(AppLanguage.ARABIC, AppLanguage.safeParse("ARABIC"))
        assertEquals(DevicePlatform.ANDROID, DevicePlatform.safeParse("ANDROID"))
    }
}
