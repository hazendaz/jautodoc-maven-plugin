/*
 * SPDX-License-Identifier: EPL-2.0
 * See LICENSE file for details.
 *
 * Copyright 2018-2026 hazendaz
 */
import java.nio.file.Files

def alpha = Files.readString(new File(basedir, "alpha/src/main/java/example/Alpha.java").toPath())
def direct = Files.readString(new File(basedir, "alpha/src/main/java/example/Direct.java").toPath())
def beta = Files.readString(new File(basedir, "beta/src/main/java/example/Beta.java").toPath())

if (!direct.contains("The Class Direct.") || !direct.contains("TODO The direct value.")) {
    throw new IllegalStateException("Direct child invocation did not honor user properties: ${direct}")
}

if (!beta.equals(context.get("beta"))) {
    throw new IllegalStateException("Direct child invocation modified another module")
}

context.put("alpha", alpha)
context.put("direct", direct)

return true
