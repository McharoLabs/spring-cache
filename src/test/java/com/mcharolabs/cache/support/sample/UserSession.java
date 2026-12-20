package com.mcharolabs.cache.support.sample;

import com.mcharolabs.cache.model.CacheEntity;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class UserSession extends CacheEntity {
    private String userId;
    private String role;
}
