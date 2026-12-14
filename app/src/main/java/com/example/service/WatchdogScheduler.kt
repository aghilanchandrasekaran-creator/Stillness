package com.example.service

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.os.Build

object WatchdogScheduler {
    const val WATCHDOG_JOB_ID = 9001
    const val WATCHDOG_REVIVE_JOB_ID = 9002
    private const val PERIODIC_INTERVAL_MS = 15 * 60 * 1000L

    fun scheduleJob(context: Context, forceReschedule: Boolean = false) {
        if (!forceReschedule && isJobScheduled(context)) return
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val component = ComponentName(context, WatchdogJobService::class.java)

        val builder = JobInfo.Builder(WATCHDOG_JOB_ID, component)
            .setPeriodic(PERIODIC_INTERVAL_MS)
            .setPersisted(true)

        runCatching {
            scheduler.schedule(builder.build())
        }
    }

    fun scheduleImmediateReviveJob(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val component = ComponentName(context, WatchdogJobService::class.java)

        val builder = JobInfo.Builder(WATCHDOG_REVIVE_JOB_ID, component)
            .setMinimumLatency(1_500L)
            .setOverrideDeadline(4_500L)

        runCatching {
            scheduler.schedule(builder.build())
        }
    }

    fun isJobScheduled(context: Context): Boolean {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            scheduler.getPendingJob(WATCHDOG_JOB_ID) != null
        } else {
            scheduler.allPendingJobs.any { it.id == WATCHDOG_JOB_ID }
        }
    }
}
