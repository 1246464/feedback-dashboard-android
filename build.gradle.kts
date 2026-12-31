// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.google.gms.google.services) apply false
}

gradle.projectsLoaded {
    val problemsReport = rootProject.layout.buildDirectory
        .file("reports/problems/problems-report.html")
        .get()
        .asFile
    if (problemsReport.exists()) {
        problemsReport.delete()
    }
}
