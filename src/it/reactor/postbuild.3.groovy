/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
import java.nio.file.Files

["alpha", "beta", "skipped"].each { module ->
    def name = module.substring(0, 1).toUpperCase() + module.substring(1)
    def source = Files.readString(
        new File(basedir, "${module}/src/main/java/example/${name}.java").toPath()
    )

    if (!source.equals(context.get(module))) {
        throw new IllegalStateException("-Dskip=true modified ${module}")
    }
}

def direct = Files.readString(
    new File(basedir, "alpha/src/main/java/example/Direct.java").toPath()
)

if (!direct.equals(context.get("direct"))) {
    throw new IllegalStateException("-Dskip=true modified Direct.java")
}

return true
