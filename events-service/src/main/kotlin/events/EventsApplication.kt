package com.example.events

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.builder.SpringApplicationBuilder

@SpringBootApplication(scanBasePackages = ["com.example.events", "com.example.common"])
class EventsApplication

fun main(args: Array<String>) {
    SpringApplicationBuilder(EventsApplication::class.java)
        .properties("spring.config.name=events")
        .run(*args)
}
