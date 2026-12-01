package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.utils.QrUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("THE98 CHAT", appName)
  }

  @Test
  fun `qr profile uri round trip`() {
    val uri = QrUtils.buildProfileUri(uid = "uid_1234567890", the98Code = "T98-AB12CD", username = "alex98")
    assertEquals("uid_1234567890", QrUtils.parseUidFromQr(uri))
    assertEquals("T98-AB12CD", QrUtils.parseUidFromQr("T98-AB12CD"))
  }
}
