package de.metas.picking.rest_api.json;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility;
import com.fasterxml.jackson.annotation.JsonProperty;
import de.metas.handlingunits.picking.job.model.PickingJobLineId;
import de.metas.workflow.rest_api.model.WFProcessId;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;

@JsonAutoDetect(fieldVisibility = Visibility.ANY, getterVisibility = Visibility.NONE, isGetterVisibility = Visibility.NONE, setterVisibility = Visibility.NONE)
@Value
@Builder
@Jacksonized
public class JsonGetHUInfoByScannedCodeRequest
{
	@NonNull String scannedCode;
	@Nullable String productNo;

	/**
	 * Picking job + line the code was scanned for. When both are set, the scanned code is resolved to its HU the
	 * same way the pick resolves it, so non-{@code HUQRCode} labels (custom weight label, LMQ, GS1) are supported.
	 * When either is missing, only a plain HU QR code can be resolved (legacy behaviour).
	 */
	@Nullable WFProcessId wfProcessId;
	@Nullable PickingJobLineId lineId;

	/** {@code true}: the response shall also carry the HU's product qty in the line's UOM ({@link JsonHUInfo#getProductQtyInLineUom()}) */
	@JsonProperty("isQtyInLineUomRequested") boolean isQtyInLineUomRequested;
}
