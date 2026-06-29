package com.jakdang.labs.api.jihun.memberassetdetails.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MemberAssetTransactionRequest {

    private List<MemberTarget> members;
    private Integer amount;
    private String reason;

    @JsonIgnoreProperties(ignoreUnknown = true)
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MemberTarget {
        private String userId;
    }
}
