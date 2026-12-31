import React, { useEffect } from 'react';
import { shallowEqual, useDispatch, useSelector } from 'react-redux';

import { trl } from '../../../utils/translations';
import { updateHeaderEntry } from '../../../actions/HeaderActions';
import { getActivityById, getLineByIdFromActivity, isAnonymousPickHUsOnTheFly } from '../../../reducers/wfProcesses';

import PickStepButton from './PickStepButton';
import ButtonWithIndicator from '../../../components/buttons/ButtonWithIndicator';
import { pickingLineScanScreenLocation } from '../../../routes/picking';
import {
  getCurrentPickFromHUQRCode,
  getQtyPickedOrRejectedTotalForLine,
  getQtyToPickForLine,
  isAllowPickingAnyHUForLine,
  isLineNotCompleted,
} from '../../../utils/picking';
import { formatQtyToHumanReadableStr } from '../../../utils/qtys';
import { closePickingJobLine, openPickingJobLine } from '../../../api/picking';
import { forgetCUEntry } from '../../../apps/picking/redux/PickingActions';
import { updateWFProcess } from '../../../actions/WorkflowActions';
import { useScreenDefinition } from '../../../hooks/useScreenDefinition';
import { getWFProcessScreenLocation } from '../../../routes/workflow_locations';
import SelectCurrentLUTUButtons from './SelectCurrentLUTUButtons';
import { startWorkflowRequest } from '../../../api/launchers';
import { toastError } from '../../../utils/toast';
import { APPLICATION_ID_Manufacturing } from '../../../apps/manufacturing/constants';
import { PICK_ON_THE_FLY_QRCODE } from './PickConfig';
import { PICKING_UNIT_TU } from '../../../reducers/wfProcesses/picking/PickingUnit';
import { getCUQtyEntryPolicy } from '../../../apps/picking/cuQtyEntry/cuQtyEntryPolicy';

const PickLineScreen = () => {
  const { history, url, applicationId, wfProcessId, activityId, lineId } = useScreenDefinition({
    screenId: 'PickLineScreen',
    back: getWFProcessScreenLocation,
  });
  const dispatch = useDispatch();

  const {
    caption,
    pickFromManufacturingOrder,
    pickFromHUQRCode,
    allowPickingAnyHU,
    allowAnonymousPickHUsOnTheFly,
    steps,
    pickingSlot,
    pickingUnit,
    packingItemName,
    catchWeightUOM,
    qtyToPick,
    qtyPicked,
    isNotCompleted,
    uom,
    manuallyClosed,
    cuQtyEntryPolicy,
    additionalHeaderProperties,
  } = useSelector((state) => getPropsFromState({ state, wfProcessId, activityId, lineId }), shallowEqual);

  useHeaderUpdate({
    url,
    caption,
    uom,
    pickingSlot,
    pickingUnit,
    packingItemName,
    qtyToPick,
    qtyPicked,
    additionalHeaderProperties,
    isLiveRefresh: cuQtyEntryPolicy.isLabelRequired,
  });

  const onPickFromManufacturingOrderClicked = () => {
    startWorkflowRequest({
      wfParameters: {
        applicationId: APPLICATION_ID_Manufacturing,
        ...pickFromManufacturingOrder.wfParameters,
      },
    })
      .then((wfProcess) => {
        dispatch(
          updateWFProcess({
            wfProcess,
            parent: { url, applicationId, wfProcessId, activityId, lineId },
          })
        );
        history.push(
          getWFProcessScreenLocation({
            applicationId: APPLICATION_ID_Manufacturing,
            wfProcessId: wfProcess.id,
          })
        );
      })
      .catch((axiosError) => toastError({ axiosError }));
  };

  // every way into the line's scan screen starts a new round: nothing is remembered from the last one (the open TU stays open)
  const startNewRound = () => dispatch(forgetCUEntry({ wfProcessId, activityId }));

  const onScanButtonClick = () => {
    startNewRound();
    history.push(
      pickingLineScanScreenLocation({
        applicationId,
        wfProcessId,
        activityId,
        lineId,
      })
    );
  };

  const onPickButtonClick = () => {
    startNewRound();
    history.push(
      pickingLineScanScreenLocation({
        applicationId,
        wfProcessId,
        activityId,
        lineId,
        qrCode: pickFromHUQRCode,
      })
    );
  };

  const onPickQtyButtonClick = () => {
    startNewRound();
    history.push(
      pickingLineScanScreenLocation({
        applicationId,
        wfProcessId,
        activityId,
        lineId,
        qrCode: PICK_ON_THE_FLY_QRCODE,
      })
    );
  };

  const onClose = () => {
    closePickingJobLine({ wfProcessId, lineId })
      .then((wfProcess) => {
        dispatch(updateWFProcess({ wfProcess }));
      })
      .then(() => history.goBack()); // go back to Picking Job
  };

  const onReOpen = () => {
    openPickingJobLine({ wfProcessId, lineId }).then((wfProcess) => {
      dispatch(updateWFProcess({ wfProcess }));
    });
  };

  const isShowPickFromManufacturingOrder = !manuallyClosed && pickFromManufacturingOrder != null;
  const isShowScanQRCodeButton = !manuallyClosed && allowPickingAnyHU && pickFromHUQRCode == null;
  const isShowPickHUButton = !manuallyClosed && pickFromHUQRCode != null;
  const isShowPickQtyButton = !manuallyClosed && allowAnonymousPickHUsOnTheFly;

  return (
    <div className="section pt-2">
      <div className="buttons">
        <SelectCurrentLUTUButtons
          applicationId={applicationId}
          wfProcessId={wfProcessId}
          activityId={activityId}
          lineId={lineId}
        />
        <br />

        {isShowPickFromManufacturingOrder && (
          <ButtonWithIndicator
            captionKey="activities.picking.PickFromManufacturingOrder"
            onClick={onPickFromManufacturingOrderClicked}
          />
        )}
        {isShowScanQRCodeButton && (
          <ButtonWithIndicator captionKey="activities.picking.scanQRCode" onClick={onScanButtonClick} />
        )}
        {isShowPickHUButton && (
          <ButtonWithIndicator captionKey="activities.picking.PickHU" onClick={onPickButtonClick} />
        )}
        {isShowPickQtyButton && (
          <ButtonWithIndicator captionKey="activities.picking.pickQtyButton" onClick={onPickQtyButtonClick} />
        )}
        {steps.length > 0 &&
          steps.map((stepItem, idx) => {
            return (
              <PickStepButton
                id={`step-${idx}-button`}
                key={idx}
                disabled={manuallyClosed}
                applicationId={applicationId}
                wfProcessId={wfProcessId}
                activityId={activityId}
                lineId={lineId}
                stepId={stepItem.pickingStepId}
                pickFromAlternatives={
                  stepItem.pickFromAlternatives ? Object.values(stepItem.pickFromAlternatives) : null
                }
                catchWeightUOM={catchWeightUOM}
                //
                uom={stepItem.uom}
                qtyToPick={stepItem.qtyToPick}
                pickFrom={stepItem.mainPickFrom}
              />
            );
          })}
        {/* not the remaining qty: in TUs it is already 0 when a part-filled TU was picked and the line is still open */}
        {!manuallyClosed && isNotCompleted && <ButtonWithIndicator captionKey="general.closeText" onClick={onClose} />}
        {manuallyClosed && <ButtonWithIndicator captionKey="general.reOpenText" onClick={onReOpen} />}
      </div>
    </div>
  );
};

const getPropsFromState = ({ state, wfProcessId, activityId, lineId }) => {
  const activity = getActivityById(state, wfProcessId, activityId);
  const line = getLineByIdFromActivity(activity, lineId);
  const stepsById = line?.steps ?? {};

  return {
    caption: line?.caption, // aka productName
    pickFromHUQRCode: getCurrentPickFromHUQRCode({ activity }),
    pickFromManufacturingOrder: line?.pickFromManufacturingOrder,
    allowPickingAnyHU: isAllowPickingAnyHUForLine({ line }),
    allowAnonymousPickHUsOnTheFly: isAnonymousPickHUsOnTheFly({ activity }),
    steps: Object.values(stepsById),
    pickingSlot: line?.pickingSlot,
    pickingUnit: line?.pickingUnit,
    packingItemName: line?.packingItemName,
    catchWeightUOM: line?.catchWeightUOM,
    uom: line?.uom,
    qtyToPick: getQtyToPickForLine({ line }),
    qtyPicked: getQtyPickedOrRejectedTotalForLine({ line }),
    isNotCompleted: isLineNotCompleted({ line }),
    manuallyClosed: line?.manuallyClosed,
    cuQtyEntryPolicy: getCUQtyEntryPolicy(line),
    additionalHeaderProperties: line?.additionalHeaderProperties,
  };
};

export const useHeaderUpdate = ({
  url,
  caption,
  pickingSlot,
  pickingUnit,
  packingItemName,
  uom,
  qtyToPick,
  qtyPicked,
  additionalHeaderProperties,
  rootDataAttributes,
  isLiveRefresh = false,
}) => {
  const dispatch = useDispatch();
  // fixed-length deps: null in Manual (refresh on url/caption only), a value key in the label-required modes
  const liveKey = isLiveRefresh
    ? JSON.stringify([
        pickingSlot?.caption,
        pickingUnit,
        packingItemName,
        uom,
        qtyToPick,
        qtyPicked,
        rootDataAttributes ?? null,
        additionalHeaderProperties?.entries ?? null,
      ])
    : null;
  useEffect(() => {
    dispatch(
      updateHeaderEntry({
        location: url,
        caption: trl('activities.picking.PickingLine'),
        values: [
          {
            caption: trl('activities.picking.PickingLine'),
            value: caption,
            bold: true,
          },
          {
            caption: trl('activities.picking.pickingSlot'),
            value: pickingSlot?.caption,
            hidden: !pickingSlot?.caption,
          },
          {
            caption: trl('general.PackingItemName'),
            value: packingItemName,
            hidden: !(pickingUnit === PICKING_UNIT_TU && packingItemName),
          },
          {
            caption: trl('activities.picking.target'),
            value: formatQtyToHumanReadableStr({ qty: qtyToPick, uom }),
          },
          {
            caption: trl('activities.picking.picked'),
            value: formatQtyToHumanReadableStr({ qty: qtyPicked, uom }),
          },
          ...(additionalHeaderProperties?.entries || []),
        ],
        rootDataAttributes,
      })
    );
  }, [url, caption, liveKey]);
};

export default PickLineScreen;
