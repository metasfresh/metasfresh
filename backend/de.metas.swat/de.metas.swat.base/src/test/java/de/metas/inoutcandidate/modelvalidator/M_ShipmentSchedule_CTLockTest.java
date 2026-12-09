package de.metas.inoutcandidate.modelvalidator;

import com.google.common.collect.ImmutableSet;
import de.metas.inoutcandidate.api.IShipmentScheduleUpdater;
import de.metas.inoutcandidate.api.impl.ShipmentScheduleBL;
import de.metas.inoutcandidate.api.impl.ShipmentScheduleCTLockGuard;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.util.Services;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.ModelValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * While a schedule is locked by the Connect-Transport final send ({@code IsCT_Locked = Y}), a USER's change of the ten override
 * columns or closing is rejected; unlocked schedules, the CT code's own writes and SYSTEM writes (auto-close on shipment
 * completion, the delivery-planning shipment date, closing a rejected pick, the recompute) are not affected.
 * <p>
 * The guard is registered with {@code ifUIAction = true}, so the framework calls it only for a save from a window (the WebUI's
 * {@code DefaultSaveHandler} marks the PO as a manual user action). POJO test models are never UI actions, so a user edit is
 * simulated here by calling the guard the way the framework does for such a save ({@link #saveAsUserEdit}).
 */
class M_ShipmentSchedule_CTLockTest
{
	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		// default: the shipment-schedule recompute is NOT running, so the guard is active
		registerUpdater(false);
	}

	/** Registers the {@link IShipmentScheduleUpdater} the interceptor reads, with the given {@code isRunning()} value. */
	private static void registerUpdater(final boolean running)
	{
		final IShipmentScheduleUpdater updater = Mockito.mock(IShipmentScheduleUpdater.class);
		Mockito.when(updater.isRunning()).thenReturn(running);
		Services.registerService(IShipmentScheduleUpdater.class, updater);
	}

	private static Stream<Object[]> overrideChanges()
	{
		return Stream.of(
				change("QtyOrdered_Override", s -> s.setQtyOrdered_Override(new BigDecimal("7"))),
				change("QtyToDeliver_Override", s -> s.setQtyToDeliver_Override(new BigDecimal("7"))),
				change("DeliveryDate_Override", s -> s.setDeliveryDate_Override(new Timestamp(1000000))),
				change("PreparationDate_Override", s -> s.setPreparationDate_Override(new Timestamp(1000000))),
				change("C_BP_Location_Override_ID", s -> s.setC_BP_Location_Override_ID(123)),
				change("C_BPartner_Override_ID", s -> s.setC_BPartner_Override_ID(123)),
				change("M_Warehouse_Override_ID", s -> s.setM_Warehouse_Override_ID(123)),
				change("DeliveryRule_Override", s -> s.setDeliveryRule_Override("F")),
				change("DeliveryViaRule_Override", s -> s.setDeliveryViaRule_Override("S")),
				change("M_Shipper_ID", s -> s.setM_Shipper_ID(123)),
				change("IsClosed", s -> s.setIsClosed(true)));
	}

	private static Object[] change(final String name, final Consumer<I_M_ShipmentSchedule> change)
	{
		return new Object[] { name, change };
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("overrideChanges")
	void lockedSchedule_rejectsUserEdit(final String columnName, final Consumer<I_M_ShipmentSchedule> change)
	{
		final I_M_ShipmentSchedule schedule = newSchedule(true);

		change.accept(schedule);

		assertThatThrownBy(() -> saveAsUserEdit(schedule))
				.as(columnName)
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(ShipmentScheduleBL.MSG_REACTIVATION_VOID_NOT_ALLOWED_BECAUSE_CT_LOCKED.toAD_Message());
	}

	/**
	 * A system write (not from a window) passes the lock: e.g. the auto-close of a partially shipped schedule on shipment
	 * completion ({@code M_ShipmentSchedule_Close_PartiallyShipped=Y}), the delivery-planning shipment generation pinning
	 * {@code DeliveryDate_Override}, or closing the schedule of a pick that was rejected.
	 */
	@ParameterizedTest(name = "{0}")
	@MethodSource("overrideChanges")
	void lockedSchedule_acceptsSystemWrite(final String columnName, final Consumer<I_M_ShipmentSchedule> change)
	{
		final I_M_ShipmentSchedule schedule = newSchedule(true);
		registerInterceptorUnderTest();

		change.accept(schedule);

		assertThatCode(() -> saveRecord(schedule)).as(columnName).doesNotThrowAnyException();
	}

	@Test
	void guard_runsForUIActionsOnly_beforeChange() throws NoSuchMethodException
	{
		final ModelChange modelChange = M_ShipmentSchedule_CTLock.class
				.getMethod("rejectChangesWhileLocked", I_M_ShipmentSchedule.class)
				.getAnnotation(ModelChange.class);

		assertThat(modelChange.ifUIAction()).as("only a user's save from a window is guarded; system writes pass").isTrue();
		assertThat(modelChange.timings()).containsExactly(ModelValidator.TYPE_BEFORE_CHANGE);
		assertThat(modelChange.ifColumnsChanged())
				.as("the annotation watches exactly the guard's locked columns plus IsClosed")
				.containsExactlyInAnyOrderElementsOf(ImmutableSet.<String>builder()
						.addAll(ShipmentScheduleCTLockGuard.getLockedColumns())
						.add(I_M_ShipmentSchedule.COLUMNNAME_IsClosed)
						.build());
	}

	@Test
	void lockedColumns_areTheTenDeliveryOverrides()
	{
		assertThat(ShipmentScheduleCTLockGuard.getLockedColumns()).containsExactlyInAnyOrder(
				I_M_ShipmentSchedule.COLUMNNAME_QtyOrdered_Override,
				I_M_ShipmentSchedule.COLUMNNAME_QtyToDeliver_Override,
				I_M_ShipmentSchedule.COLUMNNAME_DeliveryDate_Override,
				I_M_ShipmentSchedule.COLUMNNAME_PreparationDate_Override,
				I_M_ShipmentSchedule.COLUMNNAME_C_BP_Location_Override_ID,
				I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_Override_ID,
				I_M_ShipmentSchedule.COLUMNNAME_M_Warehouse_Override_ID,
				I_M_ShipmentSchedule.COLUMNNAME_DeliveryRule_Override,
				I_M_ShipmentSchedule.COLUMNNAME_DeliveryViaRule_Override,
				I_M_ShipmentSchedule.COLUMNNAME_M_Shipper_ID);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("overrideChanges")
	void unlockedSchedule_acceptsUserEdit(final String columnName, final Consumer<I_M_ShipmentSchedule> change)
	{
		final I_M_ShipmentSchedule schedule = newSchedule(false);

		change.accept(schedule);

		assertThatCode(() -> saveAsUserEdit(schedule)).as(columnName).doesNotThrowAnyException();
	}

	@Test
	void lockedSchedule_acceptsCTOwnWrites_andUnrelatedChanges()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(true);

		schedule.setIsCT_Relevant(true);
		schedule.setIsCT_ReadyForPicking(true);
		schedule.setIsScheduledForPicking(true);

		assertThatCode(() -> saveAsUserEdit(schedule)).doesNotThrowAnyException();
	}

	@Test
	void lockedFullyShippedSchedule_closingIsNotRejected()
	{
		// a fully shipped (processed) schedule has nothing left for Connect-Transport to plan: closing it changes no delivery
		final I_M_ShipmentSchedule schedule = newSchedule(true);
		schedule.setProcessed(true);
		InterfaceWrapperHelper.save(schedule);

		schedule.setIsClosed(true);

		assertThatCode(() -> saveAsUserEdit(schedule)).doesNotThrowAnyException();
	}

	@Test
	void lockedFullyShippedSchedule_overrideChangeIsRejected()
	{
		// an override change can reopen a processed schedule (e.g. a higher QtyOrdered_Override): still a delivery change
		final I_M_ShipmentSchedule schedule = newSchedule(true);
		schedule.setProcessed(true);
		InterfaceWrapperHelper.save(schedule);

		schedule.setQtyOrdered_Override(new BigDecimal("9"));

		assertThatThrownBy(() -> saveAsUserEdit(schedule))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(ShipmentScheduleBL.MSG_REACTIVATION_VOID_NOT_ALLOWED_BECAUSE_CT_LOCKED.toAD_Message());
	}

	@Test
	void lockedSchedule_reopeningIsNotRejected()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(true);
		schedule.setIsClosed(true);
		InterfaceWrapperHelper.save(schedule);

		schedule.setIsClosed(false);

		assertThatCode(() -> saveAsUserEdit(schedule)).doesNotThrowAnyException();
	}

	@Test
	void lockedSchedule_acceptsGuardedChangesWhileRecomputeRunning()
	{
		// The shipment-schedule recompute writes guarded override columns (clears QtyToDeliver_Override, fills
		// PreparationDate_Override, ...) as system bookkeeping. While the updater is running the guard is skipped, so the
		// recompute does not throw — otherwise its work package fails and poisons the system-wide recompute queue.
		// Even if such a write were flagged as a UI action, the running updater exempts it.
		registerUpdater(true);
		final I_M_ShipmentSchedule schedule = newSchedule(true);

		schedule.setQtyToDeliver_Override(new BigDecimal("7")); // changes a USER would be rejected for while locked
		schedule.setPreparationDate_Override(new Timestamp(1000000));

		assertThatCode(() -> saveAsUserEdit(schedule)).doesNotThrowAnyException();
	}

	@Test
	void interceptor_doesNotResolveTheUpdaterAtConstruction()
	{
		// The interceptor is a @Component constructed during Spring start-up, before IShipmentScheduleUpdater's
		// implementation bean is registered. Resolving it in a field initializer threw "no default constructor" and
		// stopped the app from starting (caught by the send-side cucumber E2E, not by the service-registering tests
		// above). The guard must resolve the updater lazily, inside the method, so construction touches no service.
		AdempiereTestHelper.get().init(); // reset the registry: no IShipmentScheduleUpdater registered
		assertThatCode(M_ShipmentSchedule_CTLock::new).doesNotThrowAnyException();
	}

	private static I_M_ShipmentSchedule newSchedule(final boolean locked)
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setIsCT_Locked(locked);
		saveRecord(schedule);
		return schedule;
	}

	/**
	 * Simulates a user's save from a window: the framework calls the {@code ifUIAction} guard before the change, then saves.
	 */
	private static void saveAsUserEdit(final I_M_ShipmentSchedule schedule)
	{
		new M_ShipmentSchedule_CTLock().rejectChangesWhileLocked(schedule);
		saveRecord(schedule);
	}

	private static void registerInterceptorUnderTest()
	{
		POJOLookupMap.get().addModelValidator(new M_ShipmentSchedule_CTLock());
	}
}
