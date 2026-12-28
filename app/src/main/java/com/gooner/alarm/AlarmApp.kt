package com.gooner.alarm

import android.app.Application
import android.util.Log
import com.gooner.alarm.data.AlarmDatabase
import com.gooner.alarm.data.AlarmRepository
import com.gooner.alarm.data.DefaultsStore
import com.gooner.alarm.data.SleepStore
import com.gooner.alarm.data.WeatherStore
import com.gooner.alarm.ring.RingNotifications
import com.gooner.alarm.schedule.AlarmScheduler
import com.gooner.alarm.speech.SpeechAnnouncer
import com.gooner.alarm.speech.WeatherService
import com.gooner.alarm.util.SoundStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AlarmApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        DefaultsStore.load(this)
        SleepStore.load(this)
        WeatherStore.load(this)
        container = AppContainer(this)
        RingNotifications.createChannels(this)
        // Recover the schedule whenever the process starts (for example after an app update).
        container.appScope.launch {
            runCatching { container.scheduler.scheduleNext() }
                .onFailure { Log.e("AlarmApp", "Initial schedule failed", it) }
        }
    }
}

class AppContainer(app: Application) {
    val database: AlarmDatabase = AlarmDatabase.get(app)
    val repository: AlarmRepository = AlarmRepository(database.alarmDao(), app)
    val scheduler: AlarmScheduler = AlarmScheduler(app, database.alarmDao())
    val soundStore: SoundStore = SoundStore(app)
    val weather: WeatherService = WeatherService(app)
    val speech: SpeechAnnouncer = SpeechAnnouncer(app)
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
