/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
import java.nio.file.Files

def output = Files.readString(new File(basedir, "build.log").toPath())

def modules = ["parent", "alpha", "beta", "empty", "skipped"]
modules.each { module ->
    if (!output.contains(":jautodoc (default-cli) @ ${module} ---")) {
        throw new IllegalStateException("Goal did not execute for ${module}\n${output}")
    }
}

def parentStart = output.indexOf(":jautodoc (default-cli) @ parent ---")
def alphaStart = output.indexOf(":jautodoc (default-cli) @ alpha ---")
def betaStart = output.indexOf(":jautodoc (default-cli) @ beta ---")
def emptyStart = output.indexOf(":jautodoc (default-cli) @ empty ---")
def skippedStart = output.indexOf(":jautodoc (default-cli) @ skipped ---")

if (!output.substring(parentStart, alphaStart).contains("Formatting: 0 files processed, 0 modified, 0 failed")
        || !output.substring(alphaStart, betaStart).contains("Formatting: 1 file processed, 1 modified, 0 failed")
        || !output.substring(betaStart, emptyStart).contains("Formatting: 1 file processed, 1 modified, 0 failed")
        || !output.substring(emptyStart, skippedStart).contains("Formatting: 0 files processed, 0 modified, 0 failed")
        || !output.substring(skippedStart).contains("Jautodoc is skipped")) {
    throw new IllegalStateException("Unexpected per-project results:\n${output}")
}

def alpha = Files.readString(new File(basedir, "alpha/src/main/java/example/Alpha.java").toPath())
def beta = Files.readString(new File(basedir, "beta/src/main/java/example/Beta.java").toPath())
def skipped = Files.readString(new File(basedir, "skipped/src/main/java/example/Skipped.java").toPath())

if (!alpha.contains("The Class Alpha.") || alpha.contains("Do alpha")) {
    throw new IllegalStateException("Alpha configuration was not applied: ${alpha}")
}

if (!beta.contains("The Class Beta.") || !beta.contains("Do beta") || !beta.contains("private Beta()")) {
    throw new IllegalStateException("Beta configuration was not applied: ${beta}")
}

if (skipped.contains("/**")) {
    throw new IllegalStateException("Skipped module was modified: ${skipped}")
}

context.put("beta", beta)
context.put("skipped", skipped)

Files.writeString(
    new File(basedir, "alpha/src/main/java/example/Direct.java").toPath(),
    "package example;\npublic class Direct { private int directValue; }\n"
)

return true
