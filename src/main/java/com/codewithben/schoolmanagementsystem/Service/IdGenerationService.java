package com.codewithben.schoolmanagementsystem.Service;

import com.codewithben.schoolmanagementsystem.Constants.CodeNames;
import com.codewithben.schoolmanagementsystem.DTO.IDs.IdParameters;
import com.codewithben.schoolmanagementsystem.Utility.UtilityClass;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class IdGenerationService {

    private final LookUpService lookUpService;

    public String generateEntityId(CodeNames entityName) {

        IdParameters parameters = UtilityClass.getIdPrefix(entityName);

        return parameters.getPrefix() + lookUpService.getCode(entityName, parameters.getCode());
    }
}
