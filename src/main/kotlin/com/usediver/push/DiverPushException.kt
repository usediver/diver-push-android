package com.usediver.push

/**
 * Diver refused a call. [message] is the server's own sentence, which says
 * what to fix: a key for another app, a campaign that has not been sent, a
 * token entry the server would not take.
 */
public class DiverPushException(public val statusCode: Int, message: String) : Exception(message)
