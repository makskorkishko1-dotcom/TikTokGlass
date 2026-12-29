import org.gradle.api.tasks.compile.JavaCompile

group = "app.tiktokglass"
version = "0.1.0"
// Morphe v2.3.1 configures target Java/Kotlin JVM 11. Explicit source and
// release avoid JDK 21's default source level conflicting with that target.
java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}
tasks.withType<JavaCompile>().configureEach {
    options.release.set(11)
}
patches {
    about {
        name = "TikTokGlass"
        description = "Unofficial optional gray glass action rail and local caption/creator filtering"
        source = "https://github.com/makskorkishko1-dotcom/TikTokGlass"
        author = "TikTokGlass contributors"
        contact = "N/A"
        website = "https://github.com/makskorkishko1-dotcom/TikTokGlass"
        license = "GPL-3.0-only"
    }
}
