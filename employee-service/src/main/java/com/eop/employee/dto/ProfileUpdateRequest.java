package com.eop.employee.dto;

import lombok.Data;

@Data
public class ProfileUpdateRequest {

    private String phone;
    private String address;
    private String emergencyContactName;
    private String emergencyContactPhone;

}
