package de.metas.frontend_testing.masterdata.org;

import de.metas.organization.OrgId;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

@Value
@Builder
@Jacksonized
public class JsonCreateOrgResponse
{
	@NonNull OrgId id;
}
