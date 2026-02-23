package com.github.xrs.videometadata.repository;

import com.github.xrs.videometadata.model.User;
import reactor.core.publisher.Flux;

import java.util.Collection;

public interface UserRepositoryCustom {
    Flux<User> findAllByIds(Collection<Long> ids);
}