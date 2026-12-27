package com.example.ims.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 계정별 권한 저장 요청. 보낸 목록이 그 계정의 전체 항목이 된다. */
public record UserPermissionUpdateRequestDto(@NotNull @Size(max = 500) List<@Valid @NotNull Item> items) {

    public record Item(
            @NotBlank String menuKey,
            @NotBlank String action,
            @NotBlank @Pattern(regexp = "ALLOW|DENY") String effect,
            @NotBlank @Size(max = 500) String reason) {
    }
}
