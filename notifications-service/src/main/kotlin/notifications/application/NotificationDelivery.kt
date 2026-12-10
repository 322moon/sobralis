package com.example.notifications.application

interface NotificationDelivery {
    suspend fun deliver(message: DecisionMessage)
}
