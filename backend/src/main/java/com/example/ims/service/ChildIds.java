package com.example.ims.service;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 본문으로 받은 하위 항목의 id 는 저장 대상에 이미 속한 것만 인정한다. 나머지는 새 항목이 된다. */
public final class ChildIds {

    private ChildIds() {
    }

    public static <T> void keepOwn(Collection<T> incoming, List<T> stored, Function<T, Long> id, BiConsumer<T, Long> setId) {
        if (incoming == null) {
            return;
        }
        Set<Long> own = stored == null ? Set.of()
                : stored.stream().map(id).filter(Objects::nonNull).collect(Collectors.toSet());
        incoming.stream().filter(item -> id.apply(item) == null || !own.contains(id.apply(item)))
                .forEach(item -> setId.accept(item, null));
    }
}
