package com.max

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

class MyAccessibilityService : AccessibilityService() {
    companion object { var instance: MyAccessibilityService? = null }
    
    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    
    fun goHome() { performGlobalAction(GLOBAL_ACTION_HOME) }
    fun goBack() { performGlobalAction(GLOBAL_ACTION_BACK) }
    fun lockScreen() { 
        performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) 
    }
    
    fun scroll(isScrollDown: Boolean) {
        val dm = resources.displayMetrics
        val x = dm.widthPixels / 2f
        val startY = if (isScrollDown) dm.heightPixels * 0.7f else dm.heightPixels * 0.3f
        val endY = if (isScrollDown) dm.heightPixels * 0.3f else dm.heightPixels * 0.7f
        val path = Path().apply { moveTo(x, startY); lineTo(x, endY) }
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 300)).build(), null, null)
    }
}
