package com.eop.workflow.dto;

import java.time.LocalDateTime;
import com.eop.workflow.entity.AccessStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@AllArgsConstructor
public class AccessRequestResponse {

    private Long accessId;
    private Long employeeId;
    private String employeeName;
    private String itemName;
    private AccessStatus status;
    private LocalDateTime grantedDate;

}
