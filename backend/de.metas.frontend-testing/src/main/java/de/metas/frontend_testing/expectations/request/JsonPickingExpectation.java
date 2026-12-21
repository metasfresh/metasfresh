package de.metas.frontend_testing.expectations.request;

import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;
import java.util.Map;

@Value
@Builder
@Jacksonized
public class JsonPickingExpectation
{
	/** Expected {@code PickingJobDocStatus} constant name (e.g. {@code Drafted}), matched case-insensitively. */
	@Nullable String docStatus;

	/** true = the job has a picker (Picking_User_ID set), false = unassigned */
	@Nullable Boolean pickerAssigned;

	@Nullable Map<String, JsonShipmentScheduleExpectation> shipmentSchedules;
}
