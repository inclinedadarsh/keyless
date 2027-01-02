package com.infiniteants.keyless

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowWindowManagerImpl

fun overlays(c: Context): List<View> = (shadowOf(c.getSystemService(WindowManager::class.java)) as ShadowWindowManagerImpl).views

fun texts(v: View): List<TextView> = when (v) {
    is TextView -> listOf(v)
    is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
    else -> emptyList()
}
