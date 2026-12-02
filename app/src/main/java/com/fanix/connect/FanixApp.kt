package com.fanix.connect

import android.app.Application
import com.fanix.connect.core.Db
import com.fanix.connect.core.Journal
import com.fanix.connect.core.Prefs
import com.fanix.connect.services.AlertCenter
import com.fanix.connect.services.CallCenter
import com.fanix.connect.services.ConnectionManager
import com.fanix.connect.services.DirectManager
import com.fanix.connect.services.MessageCenter
import kotlinx.coroutines.flow.MutableStateFlow

class FanixApp : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var db: Db
        private set
    lateinit var manager: ConnectionManager
        private set
    lateinit var messages: MessageCenter
        private set
    lateinit var calls: CallCenter
        private set
    lateinit var alerts: AlertCenter
        private set
    lateinit var direct: DirectManager
        private set

    /** Vrai quand l'écran de l'appli est visible. */
    @Volatile var uiVisible = false

    /** Discussion actuellement ouverte à l'écran. */
    val activeConv = MutableStateFlow<String?>(null)

    /** Discussion à ouvrir (clic sur une notification). */
    val openRequest = MutableStateFlow<String?>(null)

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        Journal.init(this)
        db = Db(this)
        manager = ConnectionManager(this, prefs)
        messages = MessageCenter(this, manager, db, prefs, this)
        calls = CallCenter(this, manager, prefs)
        alerts = AlertCenter(this, manager, prefs)
        direct = DirectManager(this, manager)
        manager.addListener(messages)
        manager.addListener(calls)
        manager.addListener(alerts)
    }
}
