package com.shubh.cliagents

import android.app.Activity
import android.os.Bundle

/**
 * Discovery marker only. CodeAssist finds this app through the intent filter in the manifest.
 * The plugin has no screen of its own, so if this is ever opened it closes straight away.
 */
class PluginInfoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        finish()
    }
}
