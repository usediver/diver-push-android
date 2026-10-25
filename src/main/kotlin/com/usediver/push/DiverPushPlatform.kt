package com.usediver.push

/** The platforms Diver Push targets a campaign at; [wireName] is what the server reads. */
public enum class DiverPushPlatform(public val wireName: String) {
    IOS("ios"),
    ANDROID("android"),
    WEB("web"),
    MACOS("macos"),
    WINDOWS("windows"),
}
