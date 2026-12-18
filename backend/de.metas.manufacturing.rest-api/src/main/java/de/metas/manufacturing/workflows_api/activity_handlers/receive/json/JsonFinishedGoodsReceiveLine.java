package de.metas.manufacturing.workflows_api.activity_handlers.receive.json;

import com.fasterxml.jackson.annotation.JsonFormat;
import de.metas.handlingunits.attribute.json.JsonAttribute;
import de.metas.manufacturing.workflows_api.activity_handlers.issue.json.JsonAllergen;
import de.metas.manufacturing.workflows_api.activity_handlers.issue.json.JsonHazardSymbol;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Value
@Builder
@Jacksonized
public class JsonFinishedGoodsReceiveLine
{
	@NonNull String id;

	boolean coproduct;
	/**
	 * {@code true} if the line's quantity is received automatically, so the client must not offer a manual receipt
	 */
	boolean readOnly;
	boolean skipReceiveTargetStep;
	/**
	 * {@code true} if a catch-weight line can only be received by scanning a code that the operator then confirms (no manual input)
	 */
	boolean catchWeightScanRequired;
	/**
	 * {@code true} if each receipt of this line is exactly one piece (scan required AND weight captured at receipt);
	 * otherwise any qty is received.
	 */
	boolean receiveOnePiecePerScan;
	@NonNull String productName;
	@NonNull String uom;
	@Nullable String catchWeightUomSymbol;
	@NonNull List<JsonHazardSymbol> hazardSymbols;
	@NonNull List<JsonAllergen> allergens;

	@NonNull BigDecimal qtyToReceive;
	@NonNull BigDecimal qtyReceived;

	@Nullable JsonHUQRCodeTarget currentReceivingHU;

	@NonNull JsonNewLUTargetsList availableReceivingTargets;
	@NonNull JsonNewTUTargetList availableReceivingTUTargets;

	/**
	 * The generic, per-line editable-attribute list: the mobile-UI Manufacturing Configuration's
	 * editable-attribute list, restricted to this line's product {@code M_AttributeSet} and to instance-level
	 * attributes, in the config's {@code SeqNo} order.
	 */
	@NonNull List<JsonAttribute> editableAttributes;

	/**
	 * Pre-filled best-before date (MHD); {@code null} if there is no default
	 */
	@Nullable @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") LocalDate defaultBestBeforeDate;

	/**
	 * Pre-filled lot number; {@code null} if there is no default
	 */
	@Nullable String defaultLotNo;
}
