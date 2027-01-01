package com.fliq.app.ui.settings

/** Pages opened from the About section of the settings panel. */
enum class InfoPage(val title: String, val sections: List<Pair<String, String>>) {

    PRIVACY(
        title = "Privacy policy",
        sections = listOf(
            "In short" to
                "Everything FLIQ records stays on your phone. FLIQ has no internet " +
                "permission, so it cannot send your data anywhere. There are no accounts, " +
                "no ads and no analytics.",

            "What FLIQ reads" to
                "When Reel detection is on, FLIQ uses Android's Accessibility service to " +
                "read what is on screen in Instagram, so it can tell when a new Reel " +
                "appears. It looks at the Reel's username and caption only to recognise " +
                "a Reel it has already counted today.\n\n" +
                "For other apps, FLIQ only notices that you have left Instagram, so it " +
                "can hide the floating counter. It does not read their content.",

            "What FLIQ saves" to
                "For each Reel counted: the date and time, whether it was an ad, and a " +
                "scrambled code made from the username and caption. The code cannot be " +
                "turned back into the original text.\n\n" +
                "FLIQ never saves usernames, captions, videos, comments, messages or " +
                "anything you type.",

            "Where it is kept" to
                "In a private database on your phone that other apps cannot open. It is " +
                "not included in Google backups.",

            "Your control" to
                "Pause Reel detection or hide the floating counter at any time from the " +
                "dashboard. Turn off FLIQ in Settings > Accessibility to stop it reading " +
                "the screen completely. Uninstalling FLIQ, or Settings > Apps > FLIQ > " +
                "Storage > Clear data, deletes everything it has saved.",

            "Changes" to
                "If a future version adds features that need the internet, such as " +
                "comparing with friends, this policy will be updated first and those " +
                "features will be optional.\n\nLast updated: 29 November 2026"
        )
    ),

    HOW_IT_WORKS(
        title = "How FLIQ counts Reels",
        sections = listOf(
            "Spotting a new Reel" to
                "Every time you swipe to a new Reel, or open one by tapping it, FLIQ " +
                "checks the screen and counts it.",

            "Counting once per day" to
                "Each Reel counts once per day. Going back to a Reel or opening it " +
                "again later does not add to your count.",

            "Fast swipes count" to
                "Doomscrolling counts. A Reel you flick past in half a second is still " +
                "a Reel you saw.",

            "Ads" to
                "Sponsored Reels are counted too and shown separately on the dashboard.",

            "Reading the spool" to
                "The dashboard draws your day as film wound on a reel. Each ring is one " +
                "Reel, with the first of the day in the middle. Ads are yellow. The rim is " +
                "your daily limit, and anything wound past it is red. On very heavy days a " +
                "ring can stand for more than one Reel.",

            "Daily limit" to
                "If you set a daily limit, the floating counter turns red and grows a " +
                "little once you reach it. With Limit alerts on, FLIQ also reminds you " +
                "each time you open Instagram after that. The daily summary arrives at " +
                "10 PM.",

            "Limits" to
                "FLIQ works by reading Instagram's screen, so an Instagram update can " +
                "occasionally change what it can see. Counts are a close estimate, not " +
                "an exact figure."
        )
    ),

    ACKNOWLEDGEMENTS(
        title = "Acknowledgements",
        sections = listOf(
            "Built with" to
                "Kotlin, Jetpack Compose, Material 3, Room and Kotlin Coroutines, " +
                "released by Google and JetBrains under the Apache License 2.0.",

            "License" to
                "FLIQ is open source under the Apache License 2.0.",

            "Fonts" to
                "The FLIQ icon and numbers are set in Gloock by Duarte Pinto. Everything " +
                "else is set in Hanken Grotesk by the Hanken Grotesk Project Authors. Both " +
                "are released under the SIL Open Font License 1.1.",

            "Project" to
                "Made as part of the Mobile Application Development (MAD) lab project at " +
                "B.M.S. College of Engineering, Bengaluru."
        )
    )
}
