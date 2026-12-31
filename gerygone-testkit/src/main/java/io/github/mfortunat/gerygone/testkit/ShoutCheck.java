package io.github.mfortunat.gerygone.testkit;

import io.github.mfortunat.gerygone.spi.TextCheck;

/** A custom check whose cleaning is easy to see: it objects to {@code !} and removes it. */
public final class ShoutCheck implements TextCheck {

    @Override
    public String id() {
        return "shout";
    }

    @Override
    public boolean violates(String text) {
        return text.contains("!");
    }

    @Override
    public boolean canClean() {
        return true;
    }

    @Override
    public String clean(String text) {
        return text.replace("!", "");
    }
}
