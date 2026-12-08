// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class Params {
    final List<Object> required = new ArrayList<>();
    final List<LocalVar> optional = new ArrayList<>();
    final List<Node> optionalDefaults = new ArrayList<>();
    @Nullable
    LocalVar rest;
    final List<Object> post = new ArrayList<>();
    final List<String> keywords = new ArrayList<>();
    final List<LocalVar> keywordLocals = new ArrayList<>();
    final List<@Nullable Node> keywordDefaults = new ArrayList<>();
    @Nullable
    LocalVar kwrest;
    boolean noKeywords;
    @Nullable
    LocalVar block;
    boolean forward;
    boolean trailingComma;
    boolean explicit;

    boolean simple() {
        return optional.isEmpty() && rest == null && post.isEmpty() && keywords.isEmpty() && kwrest == null && !noKeywords
            && !forward && allLocals(required);
    }

    private static boolean allLocals(List<Object> list) {
        for (var item : list) {
            if (!(item instanceof LocalVar)) return false;
        }
        return true;
    }

    int requiredCount() {
        return required.size() + post.size();
    }

    boolean hasKeywords() {
        return !keywords.isEmpty() || kwrest != null;
    }

    int arity(boolean lambda) {
        int required = requiredCount();
        boolean requiredKeyword = false;
        for (var def : keywordDefaults) {
            if (def == null) requiredKeyword = true;
        }
        if (requiredKeyword) required++;
        if (rest != null || forward || (!optional.isEmpty() && lambda) || (!lambda && !optional.isEmpty())) {
            return -(required + 1);
        }
        if (!requiredKeyword && (kwrest != null || !keywords.isEmpty()) && lambda) {
            return required;
        }
        return required;
    }
}
