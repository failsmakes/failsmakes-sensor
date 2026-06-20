package com.failsmakes.windowsensor.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.failsmakes.windowsensor.R
import com.failsmakes.windowsensor.model.RegisteredSensor

class RegisteredSensorAdapter(
    private val onRemoveClick: (RegisteredSensor) -> Unit
) : ListAdapter<RegisteredSensor, RegisteredSensorAdapter.ViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_registered_sensor, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvLabel: TextView       = itemView.findViewById(R.id.tvLabel)
        private val tvDeviceId: TextView    = itemView.findViewById(R.id.tvDeviceId)
        private val btnRemove: ImageButton  = itemView.findViewById(R.id.btnRemove)

        fun bind(sensor: RegisteredSensor) {
            tvLabel.text    = sensor.displayName()
            tvDeviceId.text = "ID: ${sensor.deviceId}"
            btnRemove.setOnClickListener { onRemoveClick(sensor) }
        }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<RegisteredSensor>() {
            override fun areItemsTheSame(a: RegisteredSensor, b: RegisteredSensor) =
                a.deviceId == b.deviceId
            override fun areContentsTheSame(a: RegisteredSensor, b: RegisteredSensor) =
                a == b
        }
    }
}
