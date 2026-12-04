package com.example.waya.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ConfirmRequest {

    @NotNull
    private Long expectedVersion;
}
