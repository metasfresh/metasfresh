package de.metas.connecttransport.result.async;

import com.google.common.collect.ImmutableList;
import de.metas.async.api.IWorkPackageBuilder;
import de.metas.async.api.IWorkPackageQueue;
import de.metas.async.model.I_C_Queue_Element;
import de.metas.async.model.I_C_Queue_WorkPackage;
import de.metas.async.processor.IWorkPackageQueueFactory;
import de.metas.async.spi.IWorkpackageProcessor;
import de.metas.attachments.AttachmentEntry;
import de.metas.attachments.AttachmentEntryService;
import de.metas.connecttransport.result.CTIssueReporter;
import de.metas.connecttransport.result.CTPodAttachments;
import de.metas.connecttransport.result.CTShipmentAttachmentService;
import de.metas.connecttransport.result.CTShipmentTestHelper;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.inout.InOutId;
import de.metas.organization.OrgId;
import de.metas.util.Services;
import org.adempiere.ad.trx.api.DeadlockRetryPolicy;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.DBDeadLockDetectedException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_InOut;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static de.metas.connecttransport.result.CTShipmentTestHelper.carry;
import static de.metas.connecttransport.result.CTShipmentTestHelper.completedShipment;
import static de.metas.connecttransport.result.CTShipmentTestHelper.stopPlanning;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The link of a stop's entries to a completed shipment as an async work package: what is enqueued, and what the processor does and when it fails. */
public class CTShipmentLinkAsyncTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 12, 1);
	private static final String KEY_1 = "20261201-N-1000101-D-0-12345";

	private AttachmentEntryService attachmentService;
	private CTPodAttachments podAttachments;
	private CTShipmentAttachmentService service;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setContext(Env.getCtx(), Env.CTXNAME_AD_User_ID, 100);
		CTShipmentTestHelper.registerNoteLanguage("de_DE");
		attachmentService = AttachmentEntryService.createInstanceForUnitTesting();
		podAttachments = new CTPodAttachments(attachmentService);
		service = new CTShipmentAttachmentService(attachmentService, podAttachments, new CTDeliveryPlanningRepository(), new CTRunLock(new CTTourInstanceRepository()), new CTIssueReporter());
	}

	/** The work package is built for the processor class, bound to the transaction of the completion, with the shipment as its element */
	@Test
	public void enqueue_buildsTheWorkPackageInTheTransactionOfTheCaller()
	{
		final IWorkPackageQueueFactory queueFactory = Mockito.mock(IWorkPackageQueueFactory.class);
		final IWorkPackageQueue queue = Mockito.mock(IWorkPackageQueue.class);
		final IWorkPackageBuilder builder = Mockito.mock(IWorkPackageBuilder.class);
		Services.registerService(IWorkPackageQueueFactory.class, queueFactory);
		Mockito.when(queueFactory.getQueueForEnqueuing(ArgumentMatchers.any(Properties.class), ArgumentMatchers.<Class<? extends IWorkpackageProcessor>>any())).thenReturn(queue);
		Mockito.when(queue.newWorkPackage()).thenReturn(builder);
		Mockito.when(builder.bindToThreadInheritedTrx()).thenReturn(builder);
		Mockito.when(builder.addElement(ArgumentMatchers.any())).thenReturn(builder);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, RUN_DATE.plusDays(1));
		carry(shipment, planning);

		new CTShipmentLinkEnqueuer(service).enqueue(shipment);

		Mockito.verify(queueFactory).getQueueForEnqueuing(ArgumentMatchers.any(Properties.class), ArgumentMatchers.eq(CTShipmentLinkWorkpackageProcessor.class));
		Mockito.verify(builder).bindToThreadInheritedTrx();
		Mockito.verify(builder).addElement(shipment);
		Mockito.verify(builder).buildAndEnqueue();
	}

	/** The export sysconfig is no part of the decision: a stop that was sent exists whatever the sysconfig says now */
	@Test
	public void enqueue_stopShipment_exportSysconfigBlank_enqueues()
	{
		final IWorkPackageQueueFactory queueFactory = Mockito.mock(IWorkPackageQueueFactory.class, Mockito.RETURNS_DEEP_STUBS);
		Services.registerService(IWorkPackageQueueFactory.class, queueFactory);
		Services.get(ISysConfigBL.class).setValue("de.metas.connecttransport.ScriptedExportConfigId", "", ClientId.SYSTEM, OrgId.ANY);
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, RUN_DATE.plusDays(1));
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);

		new CTShipmentLinkEnqueuer(service).enqueue(shipment);

		Mockito.verify(queueFactory).getQueueForEnqueuing(ArgumentMatchers.any(Properties.class), ArgumentMatchers.<Class<? extends IWorkpackageProcessor>>any());
	}

	/** A shipment of no stop has nothing to link: no work package */
	@Test
	public void enqueue_shipmentOfNoStop_enqueuesNothing()
	{
		final IWorkPackageQueueFactory queueFactory = Mockito.mock(IWorkPackageQueueFactory.class);
		Services.registerService(IWorkPackageQueueFactory.class, queueFactory);
		final I_M_Delivery_Planning planningWithoutStop = stopPlanning(KEY_1, RUN_DATE, RUN_DATE.plusDays(1));
		planningWithoutStop.setCT_StopKey(null);
		saveRecord(planningWithoutStop);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planningWithoutStop);

		new CTShipmentLinkEnqueuer(service).enqueue(shipment);

		Mockito.verifyZeroInteractions(queueFactory);
	}

	/** The planning names the shipment, its schedule is not allocated to it (yet) */
	@Test
	public void enqueue_stopPlanningNamesTheShipment_enqueues()
	{
		final IWorkPackageQueueFactory queueFactory = Mockito.mock(IWorkPackageQueueFactory.class, Mockito.RETURNS_DEEP_STUBS);
		Services.registerService(IWorkPackageQueueFactory.class, queueFactory);
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, RUN_DATE.plusDays(1));
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		planning.setM_InOut_ID(shipment.getM_InOut_ID());
		saveRecord(planning);

		new CTShipmentLinkEnqueuer(service).enqueue(shipment);

		Mockito.verify(queueFactory).getQueueForEnqueuing(ArgumentMatchers.any(Properties.class), ArgumentMatchers.<Class<? extends IWorkpackageProcessor>>any());
	}

	@Test
	public void processor_linksTheEntriesToTheShipmentOfTheWorkPackage()
	{
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, RUN_DATE.plusDays(1));
		podAttachments.attach(ImmutableList.of(planning), KEY_1, "Z_" + KEY_1 + ".pdf", "%PDF-1.4".getBytes(StandardCharsets.ISO_8859_1), CTPodAttachments.DOC_POD);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);
		SpringContextHolder.registerJUnitBean(CTShipmentAttachmentService.class, service);
		final I_C_Queue_WorkPackage workPackage = workPackageWithElement(shipment);
		final CTShipmentLinkWorkpackageProcessor processor = new CTShipmentLinkWorkpackageProcessor();
		processor.setC_Queue_WorkPackage(workPackage);

		final IWorkpackageProcessor.Result result = processor.processWorkPackage(workPackage, null);

		assertThat(result).isEqualTo(IWorkpackageProcessor.Result.SUCCESS);
		assertThat(attachmentService.getByReferencedRecord(shipment)).extracting(AttachmentEntry::getFilename).containsExactly("Z_" + KEY_1 + ".pdf");
	}

	/** A shipment that cannot be linked fails the work package (it stays in the queue with the error and can be retried) */
	@Test
	public void processor_failure_isThrown()
	{
		final CTShipmentAttachmentService failingService = Mockito.mock(CTShipmentAttachmentService.class);
		Mockito.doThrow(new IllegalStateException("attachment store down")).when(failingService).linkToCompletedShipment(ArgumentMatchers.any());
		SpringContextHolder.registerJUnitBean(CTShipmentAttachmentService.class, failingService);
		final I_C_Queue_WorkPackage workPackage = workPackageWithElement(completedShipment(RUN_DATE));
		final CTShipmentLinkWorkpackageProcessor processor = new CTShipmentLinkWorkpackageProcessor();
		processor.setC_Queue_WorkPackage(workPackage);

		assertThatThrownBy(() -> processor.processWorkPackage(workPackage, null)).isInstanceOf(IllegalStateException.class);
	}

	/**
	 * The link locks the runs of all the stops the shipment belongs to, so it can deadlock with another writer that locks several runs: the whole link
	 * is run again, each attempt in a transaction of its own.
	 */
	@Test
	public void linkToCompletedShipment_retriesOnDeadlock()
	{
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, RUN_DATE.plusDays(1));
		podAttachments.attach(ImmutableList.of(planning), KEY_1, "Z_" + KEY_1 + ".pdf", "%PDF-1.4".getBytes(StandardCharsets.ISO_8859_1), CTPodAttachments.DOC_POD);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);
		final CTRunLock runLock = Mockito.spy(new CTRunLock(new CTTourInstanceRepository()));
		final ITrxManager trxManager = Services.get(ITrxManager.class);
		final List<String> trxNamesOfReads = new ArrayList<>();
		Mockito.doAnswer(invocation -> {
					trxNamesOfReads.add(trxManager.getThreadInheritedTrxName());
					if (trxNamesOfReads.size() == 1)
					{
						throw new DBDeadLockDetectedException(new SQLException("deadlock detected", "40P01"), null);
					}
					return invocation.callRealMethod();
				})
				.when(runLock).readUnderRunLocks(ArgumentMatchers.any(), ArgumentMatchers.any());
		final CTShipmentAttachmentService retryingService = new CTShipmentAttachmentService(
				attachmentService, podAttachments, new CTDeliveryPlanningRepository(), runLock, new CTIssueReporter(), DeadlockRetryPolicy.builder().backoffMillis(0).build());

		retryingService.linkToCompletedShipment(InOutId.ofRepoId(shipment.getM_InOut_ID()));

		assertThat(attachmentService.getByReferencedRecord(shipment)).extracting(AttachmentEntry::getFilename).containsExactly("Z_" + KEY_1 + ".pdf");
		assertThat(trxNamesOfReads).hasSize(2).doesNotContainNull();
		assertThat(trxNamesOfReads.get(1)).as("a deadlocked transaction is not reused").isNotEqualTo(trxNamesOfReads.get(0));
	}

	private static I_C_Queue_WorkPackage workPackageWithElement(final I_M_InOut shipment)
	{
		final I_C_Queue_WorkPackage workPackage = newInstance(I_C_Queue_WorkPackage.class);
		saveRecord(workPackage);
		final I_C_Queue_Element element = newInstance(I_C_Queue_Element.class);
		element.setC_Queue_WorkPackage_ID(workPackage.getC_Queue_WorkPackage_ID());
		element.setAD_Table_ID(InterfaceWrapperHelper.getTableId(I_M_InOut.class));
		element.setRecord_ID(shipment.getM_InOut_ID());
		saveRecord(element);
		return workPackage;
	}
}
