package com.failsmakes.windowsensor.ui

import android.animation.ValueAnimator
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.failsmakes.windowsensor.R
import com.failsmakes.windowsensor.model.SensorData

class SensorAdapter(
    private val onCardClick: (SensorData) -> Unit
) : ListAdapter<SensorData, SensorAdapter.SensorViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SensorViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_sensor_card, parent, false)
        return SensorViewHolder(view)
    }

    override fun onBindViewHolder(holder: SensorViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class SensorViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

        private val tvDeviceId: TextView      = itemView.findViewById(R.id.tvDeviceId)
        private val tvDeviceIdSmall: TextView = itemView.findViewById(R.id.tvDeviceIdSmall)
        private val tvStatus: TextView      = itemView.findViewById(R.id.tvStatus)
        private val ivStatusIcon: ImageView = itemView.findViewById(R.id.ivStatusIcon)
        private val pbBattery: ProgressBar  = itemView.findViewById(R.id.pbBattery)
        private val tvBattery: TextView     = itemView.findViewById(R.id.tvBattery)
        private val tvLastSeen: TextView    = itemView.findViewById(R.id.tvLastSeen)
        private val tvVoltage: TextView     = itemView.findViewById(R.id.tvVoltage)
        private val vStatusBar: View        = itemView.findViewById(R.id.vStatusBar)

        fun bind(sensor: SensorData) {
            val ctx            = itemView.context
            val effectiveStatus = sensor.effectiveStatus()
            val isOpen         = effectiveStatus == SensorData.STATUS_OPEN
            val isTimedOut     = sensor.isTimedOut()

            // Cihaz adı (öncelik: yerel etiket > device_name > deviceId) + küçük ID
            tvDeviceId.text      = sensor.displayName()
            tvDeviceIdSmall.text = "ID: ${sensor.deviceId}"

            // Durum metni ve renk
            tvStatus.text = when {
                isTimedOut && !isOpen -> "Kapalı"
                isOpen                -> "Açık"
                else                  -> "Kapalı"
            }

            val statusColor = if (isOpen && !isTimedOut) {
                ContextCompat.getColor(ctx, R.color.status_open)
            } else {
                ContextCompat.getColor(ctx, R.color.status_closed)
            }
            tvStatus.setTextColor(statusColor)
            vStatusBar.setBackgroundColor(statusColor)

            // İkon
            ivStatusIcon.setImageResource(
                if (isOpen && !isTimedOut) R.drawable.ic_window_open
                else R.drawable.ic_window_closed
            )
            ivStatusIcon.setColorFilter(statusColor)

            // Pil bar (animasyonlu)
            animateProgress(pbBattery, sensor.batteryPct)
            tvBattery.text = "${sensor.batteryPct}%"
            pbBattery.progressTintList = android.content.res.ColorStateList.valueOf(
                when {
                    sensor.batteryPct > 50  -> ContextCompat.getColor(ctx, R.color.battery_good)
                    sensor.batteryPct > 20  -> ContextCompat.getColor(ctx, R.color.battery_mid)
                    else                    -> ContextCompat.getColor(ctx, R.color.battery_low)
                }
            )

            // Voltaj
            tvVoltage.text = "%.2fV".format(sensor.voltage)

            // Son görülme
            tvLastSeen.text = sensor.lastSeenLabel()
            if (isTimedOut) {
                tvLastSeen.setTextColor(ContextCompat.getColor(ctx, R.color.status_closed))
            } else {
                tvLastSeen.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
            }

            // Kart tıklama
            itemView.setOnClickListener { onCardClick(sensor) }
        }

        private fun animateProgress(bar: ProgressBar, target: Int) {
            val animator = ValueAnimator.ofInt(bar.progress, target)
            animator.duration = 600
            animator.addUpdateListener { bar.progress = it.animatedValue as Int }
            animator.start()
        }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<SensorData>() {
            override fun areItemsTheSame(a: SensorData, b: SensorData) =
                a.deviceId == b.deviceId

            override fun areContentsTheSame(a: SensorData, b: SensorData) = a == b
        }
    }
}
