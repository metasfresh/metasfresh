package de.metas.frontend_testing.expectations;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Stopwatch;
import com.google.common.collect.ImmutableList;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.common.util.time.SystemTime;
import de.metas.frontend_testing.expectations.AssertExpectationsCommandServices.ShipmentAllocation;
import de.metas.frontend_testing.expectations.request.JsonHUExpectation;
import de.metas.frontend_testing.expectations.request.QtyAndUOMString;
import de.metas.frontend_testing.masterdata.Identifier;
import de.metas.frontend_testing.masterdata.MasterdataContext;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.QtyTU;
import de.metas.handlingunits.generichumodel.HUType;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_InOutLine;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.handlingunits.storage.IHUProductStorage;
import de.metas.logging.LogManager;
import de.metas.process.AdProcessId;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.util.GuavaCollectors;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.AttributeCode;
import org.adempiere.mm.attributes.api.ImmutableAttributeSet;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.warehouse.LocatorId;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.model.I_M_InOut;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

import java.time.Duration;
import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.Objects;
import java.util.function.Function;

import static de.metas.frontend_testing.expectations.assertions.Assertions.assertThat;
import static de.metas.frontend_testing.expectations.assertions.Assertions.fail;
import static de.metas.frontend_testing.expectations.assertions.Assertions.softly;
import static de.metas.frontend_testing.expectations.assertions.Assertions.softlyPutContext;
import static java.util.Collections.nCopies;

@Builder
class AssertHUExpectationsCommand
{
	@NonNull private static final Logger logger = LogManager.getLogger(AssertHUExpectationsCommand.class);
	@NonNull private final AssertExpectationsCommandServices services;
	@NonNull private final MasterdataContext context;
	@NonNull final Map<String, JsonHUExpectation> expectations;

	private static final Duration SHIPMENT_TIMEOUT = Duration.ofSeconds(60);
	/** How long the printing queue count must stay after it reached the expected one, so that a record created shortly after is counted too. */
	private static final Duration PRINTING_QUEUE_SETTLE_TIME = Duration.ofSeconds(3);

	private final HashMap<HuId, I_M_HU> husCache = new HashMap<>();

	/**
	 * How long to poll for the async-generated shipment-line assignment before failing.
	 * Shipment generation runs in a background workpackage (PickingShipmentService uses
	 * {@code waitForShipments(false)}), so the {@code M_HU_Assignment} linking the packed HU to its
	 * shipment line appears shortly after the picking job completes; once committed the poll sees it
	 * within ~1s. This ceiling only needs to cover the workpackage's run time and MUST stay below the
	 * Playwright per-test timeout (120s) so a genuine "shipment never generated" failure surfaces here
	 * with a clear message rather than as an opaque Playwright test-timeout.
	 */
	private static final Duration SHIPPED_ASSERTION_TIMEOUT = Duration.ofSeconds(60);

	void execute()
	{
		expectations.forEach(this::assertHU);
	}

	private I_M_HU getHUById(@NonNull final HuId huId) {return husCache.computeIfAbsent(huId, services::getHUById);}

	private void addHUsToCache(@NonNull final Collection<I_M_HU> hus) {hus.forEach(this::addHUToCache);}

	private void addHUToCache(@NonNull final I_M_HU hu) {husCache.put(HuId.ofRepoId(hu.getM_HU_ID()), hu);}

	private void assertHU(@NonNull String huMatcherStr, @NonNull final JsonHUExpectation expectation)
	{
		softly(() -> {
			softlyPutContext("huMatcherStr", huMatcherStr);
			softlyPutContext("expectation", expectation);

			final HuId huId = getHUIdByMatcherString(huMatcherStr);
			softlyPutContext("huId", context.describeId(huId));

			assertHU(huId, expectation);
		});
	}

	private void assertHU(@NonNull final HuId huId, final @NotNull JsonHUExpectation expectation)
	{
		if (expectation.getWarehouse() != null || expectation.getLocator() != null)
		{
			final I_M_HU hu = getHUById(huId);
			final LocatorId actualLocatorId = IHandlingUnitsBL.extractLocatorId(hu);

			if (expectation.getWarehouse() != null)
			{
				final WarehouseId expectedWarehouseId = context.getId(expectation.getWarehouse(), WarehouseId.class);
				assertThat(actualLocatorId.getWarehouseId()).as("Warehouse").isEqualTo(expectedWarehouseId);
			}
			if (expectation.getLocator() != null)
			{
				final LocatorId expectedLocatorId = context.getId(expectation.getLocator(), LocatorId.class);
				assertThat(actualLocatorId).as("Locator").isEqualTo(expectedLocatorId);
			}
		}

		if (expectation.getBpartner() != null)
		{
			final I_M_HU hu = getHUById(huId);
			final BPartnerId expectedBPartnerId = expectation.getBpartner().isNullPlaceholder()
					? null
					: context.getId(expectation.getBpartner(), BPartnerId.class);
			assertThat(BPartnerId.ofRepoIdOrNull(hu.getC_BPartner_ID()))
					.as("C_BPartner_ID")
					.isEqualTo(expectedBPartnerId);
		}

		if (expectation.getBpartnerLocation() != null)
		{
			final I_M_HU hu = getHUById(huId);
			final BPartnerLocationId expectedBPLocationId = expectation.getBpartnerLocation().isNullPlaceholder()
					? null
					: context.getBPartnerLocationId(expectation.getBpartnerLocation());
			assertThat(BPartnerLocationId.ofRepoIdOrNull(hu.getC_BPartner_ID(), hu.getC_BPartner_Location_ID()))
					.as("C_BPartner_Location_ID")
					.isEqualTo(expectedBPLocationId);
		}

		if (expectation.getHuStatus() != null)
		{
			final I_M_HU hu = getHUById(huId);
			assertThat(hu.getHUStatus()).as("HUStatus").isEqualTo(expectation.getHuStatus());
		}

		if (expectation.getBpartner() != null)
		{
			final I_M_HU hu = getHUById(huId);
			final BPartnerId expectedBPartnerId = context.getId(expectation.getBpartner(), BPartnerId.class);
			assertThat(BPartnerId.ofRepoIdOrNull(hu.getC_BPartner_ID())).as("HU consignee C_BPartner_ID").isEqualTo(expectedBPartnerId);
		}

		if (Boolean.TRUE.equals(expectation.getConsigneeCleared()))
		{
			final I_M_HU hu = getHUById(huId);
			assertThat(hu.getC_BPartner_ID() <= 0).as("HU consignee cleared (C_BPartner_ID <= 0)").isEqualTo(true);
		}

		if (expectation.getHuType() != null)
		{
			final I_M_HU hu = getHUById(huId);
			final HUType expectedHuType = HUType.ofCode(expectation.getHuType());
			assertThat(services.getHUUnitType(hu)).as("HUType").isEqualTo(expectedHuType);
		}

		if (expectation.getPackingInstructions() != null)
		{
			final I_M_HU hu = getHUById(huId);
			assertThat(services.handlingUnitsBL.getPIId(hu))
					.as("M_HU_PI_ID")
					.isEqualTo(context.getId(expectation.getPackingInstructions(), HuPackingInstructionsId.class));
		}

		if (expectation.getIsAggregatedTU() != null)
		{
			final I_M_HU hu = getHUById(huId);
			assertThat(services.handlingUnitsBL.isAggregateHU(hu))
					.as("IsAggregatedTU")
					.isEqualTo(expectation.getIsAggregatedTU());
		}

		if (expectation.getQtyTUs() != null)
		{
			final I_M_HU hu = getHUById(huId);
			assertThat(services.handlingUnitsBL.isTransportUnitOrAggregate(hu))
					.as("isTransportUnitOrAggregate")
					.isEqualTo(true);
			assertThat(computeQtyTUs(hu))
					.as("QtyTUs")
					.isEqualTo(expectation.getQtyTUs());
		}

		if (expectation.getParentPIItemQtyTUs() != null)
		{
			final Integer parentPIItemQtyTUs = services.getParentPIItemQtyTUs(huId);
			if (parentPIItemQtyTUs == null)
			{
				fail("ParentPIItemQtyTUs: expected " + expectation.getParentPIItemQtyTUs() + " but the HU is not attached to a parent LU via a packing instruction item");
			}
			else
			{
				assertThat(parentPIItemQtyTUs)
						.as("ParentPIItemQtyTUs")
						.isEqualTo(expectation.getParentPIItemQtyTUs());
			}
		}

		if (expectation.getStorages() != null)
		{
			assertHUStorages(expectation.getStorages(), huId);
		}

		if (expectation.getAttributes() != null)
		{
			HUAttributeAssertions.assertAttributes(services, expectation.getAttributes(), huId);
		}

		if (expectation.getAttributesAbsent() != null)
		{
			assertAttributesAbsent(expectation.getAttributesAbsent(), huId);
		}

		if (expectation.getAttributesNotEmpty() != null)
		{
			assertAttributesNotEmpty(expectation.getAttributesNotEmpty(), huId);
		}

		if (expectation.getIsShipmentCompleted() != null)
		{
			assertShipmentCompleted(expectation.getIsShipmentCompleted(), huId);
		}

		if (expectation.getShippedTUCount() != null)
		{
			assertShippedTUCount(expectation.getShippedTUCount(), huId);
		}

		if (expectation.getArchiveProcessId() != null && expectation.getArchiveCount() == null)
		{
			throw new AdempiereException("archiveProcessId requires archiveCount: " + expectation);
		}
		if (expectation.getArchiveCount() != null)
		{
			assertThat(services.countArchivesOfHU(huId, expectation.getArchiveProcessId())).as("AD_Archive count").isEqualTo(expectation.getArchiveCount());
		}
		if (expectation.getPrintingQueueCount() != null)
		{
			assertThat(waitForPrintingQueueCount(huId, expectation.getArchiveProcessId(), expectation.getPrintingQueueCount())).as("C_Printing_Queue count").isEqualTo(expectation.getPrintingQueueCount());
		}

		if (expectation.getTus() != null)
		{
			final I_M_HU hu = getHUById(huId);
			assertThat(services.getHUUnitType(hu)).as("HUUnitType").isEqualTo(HUType.LoadLogistiqueUnit);
			assertTUs(expectation.getTus(), huId);
		}
		if (expectation.getCus() != null)
		{
			assertCUs(expectation.getCus(), Boolean.TRUE.equals(expectation.getCusInAnyOrder()), huId);
		}

		if (expectation.getShipped() != null)
		{
			assertShipped(huId, expectation.getShipped());
		}
	}

	private QtyTU computeQtyTUs(final I_M_HU hu)
	{
		if (services.handlingUnitsBL.isLoadingUnit(hu))
		{
			QtyTU qtyTUsTotal = QtyTU.ZERO;
			final List<I_M_HU> tus = services.getIncludedHUs(HuId.ofRepoId(hu.getM_HU_ID()));
			addHUsToCache(tus);
			for (final I_M_HU tu : tus)
			{
				final QtyTU qtyTUs = services.handlingUnitsBL.getTUsCount(tu);
				qtyTUsTotal = qtyTUsTotal.add(qtyTUs);
			}
			return qtyTUsTotal;
		}
		else
		{
			return services.handlingUnitsBL.getTUsCount(hu);
		}
	}

	private void assertHUStorages(@NonNull final Map<String, String> expectations, @NonNull final HuId huId)
	{
		if (expectations.isEmpty())
		{
			return;
		}

		final HashMap<ProductId, IHUProductStorage> actualStorages = services.getHUStorage(huId)
				.streamProductStorages()
				.collect(GuavaCollectors.toHashMapByKey(IHUProductStorage::getProductId));

		softly(() -> {
			softlyPutContext("expectedStorages", expectations);
			softlyPutContext("actualStorages", ImmutableList.copyOf(actualStorages.values()));

			expectations.forEach((productIdentifierStr, expectedQtyStr) -> {
				final Identifier productIdentifier = Identifier.ofString(productIdentifierStr);
				softlyPutContext("productIdentifier", productIdentifier);

				final ProductId productId = context.getId(productIdentifier, ProductId.class);
				softlyPutContext("productId", productId);

				final IHUProductStorage actualStorage = actualStorages.remove(productId);
				if (actualStorage == null)
				{
					fail("No storage found for product " + context.describeId(productId) + " in HU " + context.describeId(huId));
				}
				else
				{
					assertHUStorage(QtyAndUOMString.parseString(expectedQtyStr), actualStorage);
				}
			});

			assertThat(actualStorages).as("remaining not matched by expectations storages").isEmpty();
		});
	}

	private void assertHUStorage(@NonNull final QtyAndUOMString expectedQtyStr, @NonNull final IHUProductStorage actualStorage)
	{
		assertThat(actualStorage.getQty()).as("Qty").isEqualTo(expectedQtyStr.toQuantity());
	}

	private HuId getHUIdByMatcherString(@NonNull final String matcherStr)
	{
		final HuId huId = context.getOptionalId(Identifier.ofString(matcherStr), HuId.class).orElse(null);
		if (huId != null)
		{
			return huId;
		}

		// Allow raw numeric HU IDs (e.g. returned by the massPrinting/scan REST response in packedHUIds).
		try
		{
			final int numericId = Integer.parseInt(matcherStr.trim());
			return HuId.ofRepoId(numericId);
		}
		catch (final NumberFormatException ignored)
		{
			// not a numeric id — fall through to QR code lookup
		}

		return services.getHuIdByQRCode(HUQRCode.fromGlobalQRCodeJsonString(matcherStr));
	}

	private void assertAttributesAbsent(@NonNull final List<String> attributeCodes, @NonNull final HuId huId)
	{
		if (attributeCodes.isEmpty())
		{
			return;
		}

		final I_M_HU hu = services.getHUById(huId);
		assertAttributesAbsent(attributeCodes, hu);
	}

	private void assertAttributesAbsent(@NonNull final List<String> attributeCodes, @NonNull final I_M_HU hu)
	{
		if (attributeCodes.isEmpty())
		{
			return;
		}

		assertAttributesAbsent(attributeCodes, services.getAttributes(hu));
	}

	/**
	 * Asserts that none of the given attribute codes is materialized on {@code actualAttributes} — i.e. the
	 * HU carries no such attribute at all, so it is neutral for them. The check is {@link ImmutableAttributeSet#hasAttribute}
	 * (attribute present in the set), not a value-is-null test: an implementation that wrongly stamped the size on
	 * the shared container HU (TU / LU) would materialize the code here, making {@code hasAttribute} return
	 * {@code true}, and fail. Used to positively guard that a mixed-size container stays attribute-neutral.
	 * <p>
	 * Package-visible + {@code static} so the pure check can be unit-tested against a hand-built
	 * {@link ImmutableAttributeSet} without a running HU stack.
	 */
	static void assertAttributesAbsent(@NonNull final List<String> attributeCodes, @NonNull final ImmutableAttributeSet actualAttributes)
	{
		if (attributeCodes.isEmpty())
		{
			return;
		}

		softly(() -> {
			softlyPutContext("expectedAbsentAttributes", attributeCodes);
			softlyPutContext("actualAttributes", actualAttributes);

			for (final String attributeCodeStr : attributeCodes)
			{
				final AttributeCode attributeCode = AttributeCode.ofString(attributeCodeStr);
				softlyPutContext("attributeCode", attributeCode);

				if (actualAttributes.hasAttribute(attributeCode))
				{
					fail("Expected attribute " + attributeCode + " to be ABSENT on this HU"
							+ " but it is present with value <" + actualAttributes.getValueAsString(attributeCode) + ">");
				}
			}
		});
	}

	private void assertAttributesNotEmpty(@NonNull final List<String> attributeCodes, @NonNull final HuId huId)
	{
		final ImmutableAttributeSet actualAttributes = services.getAttributes(getHUById(huId));
		softly(() -> {
			softlyPutContext("attributesNotEmpty", attributeCodes);
			softlyPutContext("actualAttributes", actualAttributes);
			for (final String attributeCodeStr : attributeCodes)
			{
				final AttributeCode attributeCode = AttributeCode.ofString(attributeCodeStr);
				softlyPutContext("attributeCode", attributeCode);
				assertThat(actualAttributes.hasAttribute(attributeCode)).as("has attribute " + attributeCode).isEqualTo(true);
				final String actualValue = actualAttributes.getValueAsString(attributeCode);
				assertThat(actualValue != null && !actualValue.trim().isEmpty()).as("attribute " + attributeCode + " not empty (actual: " + actualValue + ")").isEqualTo(true);
			}
		});
	}

	/**
	 * Completing the consolidation job only enqueues the shipment generation (async), so poll until all allocations of the LU
	 * point to a completed shipment, or the timeout elapses.
	 */
	private void assertShipmentCompleted(final boolean expected, @NonNull final HuId huId)
	{
		if (!expected)
		{
			throw new AdempiereException("isShipmentCompleted=false is not supported (it would pass before the async shipment generation ran); only true can be asserted");
		}

		final List<ShipmentAllocation> allocations = waitForShipmentCompleted(huId);
		final boolean completed = isShipmentCompleted(allocations);
		assertThat(completed).as("Shipment completed (M_InOut.DocStatus of the LU's picked-qty records: " + allocations + ")").isEqualTo(true);
	}

	/** Number of distinct TUs ({@code M_ShipmentSchedule_QtyPicked.M_TU_HU_ID}) of the LU whose shipment is completed; pins that ALL crates were shipped, not just some. */
	private void assertShippedTUCount(final int expected, @NonNull final HuId luId)
	{
		final List<ShipmentAllocation> allocations = waitForShipmentCompleted(luId);
		final long actual = allocations.stream()
				.filter(ShipmentAllocation::isShipmentCompleted)
				.map(ShipmentAllocation::getTuId)
				.filter(Objects::nonNull)
				.distinct()
				.count();
		assertThat((int)actual).as("Shipped TU count (picked-qty records of the LU: " + allocations + ")").isEqualTo(expected);
	}

	private List<ShipmentAllocation> waitForShipmentCompleted(@NonNull final HuId luId)
	{
		final Stopwatch stopwatch = Stopwatch.createStarted();
		List<ShipmentAllocation> allocations;
		while (true)
		{
			allocations = services.getShipmentAllocationsByLU(luId);
			if (isShipmentCompleted(allocations) || stopwatch.elapsed().compareTo(SHIPMENT_TIMEOUT) >= 0)
			{
				break;
			}
			try
			{
				Thread.sleep(1000);
			}
			catch (final InterruptedException e)
			{
				Thread.currentThread().interrupt();
				break;
			}
		}
		return allocations;
	}

	/**
	 * @return the printing queue count once it reached the expected one and then stayed for {@link #PRINTING_QUEUE_SETTLE_TIME} (so a record that
	 * comes later is counted too), or the last count after {@link #SHIPMENT_TIMEOUT} (queue records may be created after the archive)
	 */
	private int waitForPrintingQueueCount(@NonNull final HuId huId, @Nullable final AdProcessId processId, final int expected)
	{
		final Stopwatch stopwatch = Stopwatch.createStarted();
		while (true)
		{
			final int count = services.countPrintingQueueRecordsOfHU(huId, processId);
			if (count >= expected)
			{
				return sleep(PRINTING_QUEUE_SETTLE_TIME) ? services.countPrintingQueueRecordsOfHU(huId, processId) : count;
			}
			if (stopwatch.elapsed().compareTo(SHIPMENT_TIMEOUT) >= 0 || !sleep(Duration.ofSeconds(1)))
			{
				return count;
			}
		}
	}

	/** @return false if interrupted */
	private static boolean sleep(@NonNull final Duration duration)
	{
		try
		{
			Thread.sleep(duration.toMillis());
			return true;
		}
		catch (final InterruptedException e)
		{
			Thread.currentThread().interrupt();
			return false;
		}
	}

	private static boolean isShipmentCompleted(@NonNull final List<ShipmentAllocation> allocations)
	{
		return !allocations.isEmpty() && allocations.stream().allMatch(ShipmentAllocation::isShipmentCompleted);
	}

	private void assertTUs(@NonNull final List<JsonHUExpectation> expectations, @NonNull final HuId luId)
	{
		final ArrayList<I_M_HU> tus = new ArrayList<>(services.getIncludedHUs(luId));
		tus.sort(Comparator.comparing(I_M_HU::getM_HU_ID)); // make sure we are iterating them in the creation order
		addHUsToCache(tus);

		assertThat(tus).hasSameSize(expectations);

		softly(() -> {
			softlyPutContext("TUs: luId", context.describeId(luId));
			softlyPutContext("TUs: expectations", expectations);
			softlyPutContext("TUs: actual TUs", tus);

			for (int i = 0; i < expectations.size(); i++)
			{
				softlyPutContext("TUs: index", i);

				final JsonHUExpectation expectation = expectations.get(i);
				softlyPutContext("TUs: expectation", expectation);

				final I_M_HU tu = tus.get(i);
				softlyPutContext("TUs: actual TU", tu);

				final HuId tuId = HuId.ofRepoId(tu.getM_HU_ID());

				// Bind this LU-child TU as an identifier (if requested) so a later
				// getHUQRCodeByIdentifier can resolve the inner concrete TU's QR code. The
				// receivedHUs.tu binder cannot reach it (it walks upward from the received HU, which
				// is recorded against the top-level LU). Register-or-verify, same as receivedHUs.
				if (expectation.getTu() != null)
				{
					context.putSameOrMissingId("tu", expectation.getTu(), tuId, HuId.class);
				}

				assertHU(tuId, expectation);
			}
		});

	}

	/**
	 * Orders {@code actuals} like {@code expectations}: an expectation with a qty takes the first unused actual of that qty;
	 * the others (no qty, or no actual of that qty) take the remaining actuals in their given order, so a wrong qty still fails the per-CU check.
	 */
	@VisibleForTesting
	static <E, A> List<A> alignByQty(
			@NonNull final List<E> expectations,
			@NonNull final Function<E, Quantity> expectedQtyOf,
			@NonNull final List<A> actuals,
			@NonNull final Function<A, Quantity> actualQtyOf)
	{
		if (expectations.size() != actuals.size())
		{
			return actuals; // the size check of the caller reports it
		}

		final ArrayList<A> unused = new ArrayList<>(actuals);
		final ArrayList<A> result = new ArrayList<>(nCopies(expectations.size(), (A)null));
		for (int i = 0; i < expectations.size(); i++)
		{
			final Quantity expectedQty = expectedQtyOf.apply(expectations.get(i));
			if (expectedQty == null)
			{
				continue;
			}
			for (final A actual : unused)
			{
				if (expectedQty.equals(actualQtyOf.apply(actual)))
				{
					result.set(i, actual);
					unused.remove(actual);
					break;
				}
			}
		}
		for (int i = 0; i < result.size(); i++)
		{
			if (result.get(i) == null)
			{
				result.set(i, unused.remove(0));
			}
		}
		return result;
	}

	private void assertCUs(@NonNull final List<JsonHUExpectation.CU> expectations, final boolean anyOrder, @NonNull final HuId huId)
	{
		final ArrayList<I_M_HU> sortedCUs = new ArrayList<>(services.getCUs(huId));
		sortedCUs.sort(Comparator.comparing(I_M_HU::getM_HU_ID)); // make sure we are iterating them in the creation order
		final List<I_M_HU> cus = anyOrder
				? alignByQty(
				expectations, expectation -> expectation.getQty() != null ? expectation.getQty().toQuantity() : null,
				sortedCUs, cu -> services.getSingleProductStorage(cu).getQty())
				: sortedCUs;

		assertThat(cus).hasSameSize(expectations);

		softly(() -> {
			softlyPutContext("CUs: huId", context.describeId(huId));
			softlyPutContext("CUs: expectations", expectations);
			softlyPutContext("CUs: actual CUs", cus);

			for (int i = 0; i < expectations.size(); i++)
			{
				softlyPutContext("CUs: index", i);

				final JsonHUExpectation.CU expectation = expectations.get(i);
				softlyPutContext("CUs: expectation", expectation);

				final I_M_HU cu = cus.get(i);
				softlyPutContext("CUs: actual CU", cu);

				assertCU(expectation, cu);
			}
		});
	}

	private void assertCU(final JsonHUExpectation.CU expectation, final I_M_HU cu)
	{
		if (expectation.getQty() != null)
		{
			final IHUProductStorage storage = services.getSingleProductStorage(cu);
			assertThat(storage.getQty()).as("Qty").isEqualTo(expectation.getQty().toQuantity());
		}

		if (expectation.getAttributes() != null)
		{
			HUAttributeAssertions.assertAttributes(services, expectation.getAttributes(), cu);
		}

		if (expectation.getAttributesAbsent() != null)
		{
			assertAttributesAbsent(expectation.getAttributesAbsent(), cu);
		}
	}

	/**
	 * Asserts whether the given HU is (or is not) assigned to a sales-shipment line.
	 *
	 * <p>When {@code expectedShipped=true}: polls (up to {@link #SHIPPED_ASSERTION_TIMEOUT}) until
	 * {@link #getSalesShipmentLinesForHU(I_M_HU)} returns at least one line belonging to a
	 * sales shipment ({@code M_InOut.IsSOTrx=Y}).  Shipment assignment is async, so polling is required.
	 *
	 * <p>When {@code expectedShipped=false}: a single check is performed (no polling); asserts
	 * the HU is NOT on any sales-shipment line.
	 */
	private void assertShipped(@NonNull final HuId huId, final boolean expectedShipped)
	{
		final I_M_HU hu = getHUById(huId);

		if (expectedShipped)
		{
			// Poll until the HU appears on a sales-shipment line (assignment is async).
			final Stopwatch stopwatch = Stopwatch.createStarted();
			List<I_M_InOutLine> salesShipmentLines = getSalesShipmentLinesForHU(hu);
			while (salesShipmentLines.isEmpty() && stopwatch.elapsed().compareTo(SHIPPED_ASSERTION_TIMEOUT) < 0)
			{
				logger.info("Waiting for HU {} to appear on a sales-shipment line (elapsed: {})", huId, stopwatch);
				try
				{
					//noinspection BusyWait
					Thread.sleep(1000);
				}
				catch (final InterruptedException e)
				{
					Thread.currentThread().interrupt();
					throw new AdempiereException("Interrupted while waiting for HU " + huId + " to be shipped", e);
				}
				salesShipmentLines = getSalesShipmentLinesForHU(hu);
			}

			if (salesShipmentLines.isEmpty())
			{
				throw new AdempiereException("HU " + huId + " is not assigned to any sales-shipment line after " + stopwatch);
			}
		}
		else
		{
			// shipped=false: assert NOT on any sales-shipment line (single check, no poll needed).
			// Refresh to avoid a stale husCache entry yielding a wrong-clean result.
			InterfaceWrapperHelper.refresh(hu);
			final List<I_M_InOutLine> salesShipmentLines = getSalesShipmentLinesForHU(hu);
			assertThat(salesShipmentLines)
					.as("sales-shipment lines for HU " + huId + " (expected none)")
					.isEmpty();
		}
	}

	/**
	 * Returns all {@link I_M_InOutLine} records that belong to a <em>sales</em> shipment
	 * ({@code M_InOut.IsSOTrx=Y}) and are associated with the given HU.
	 */
	private List<I_M_InOutLine> getSalesShipmentLinesForHU(@NonNull final I_M_HU hu)
	{
		final List<I_M_InOutLine> lines = services.getInOutLinesForHU(hu);

		// Load each distinct M_InOut_ID at most once to avoid redundant DB round-trips
		// in the hot polling loop (up to 60 iterations × N HUs).
		// Use a HashMap (not Collectors.toMap) because load() may return null,
		// and Collectors.toMap throws NPE on null values.
		final Map<Integer, I_M_InOut> inOutById = new HashMap<>();
		lines.stream()
				.map(I_M_InOutLine::getM_InOut_ID)
				.distinct()
				.forEach(id -> inOutById.put(id, InterfaceWrapperHelper.load(id, I_M_InOut.class)));

		return lines.stream()
				.filter(line -> {
					final I_M_InOut inOut = inOutById.get(line.getM_InOut_ID());
					return inOut != null && inOut.isSOTrx();
				})
				.collect(Collectors.toList());
	}

}
