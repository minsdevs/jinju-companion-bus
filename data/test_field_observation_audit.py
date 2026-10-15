"""Synthetic input privacy, chronology and candidate ambiguity checks."""
from copy import deepcopy
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import field_observation_audit as audit


class ObservationAuditTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.sources = self.root/'sources'
        self.sources.mkdir()
        self.stops = self.root/'stops.json'
        self.stops.write_text(json.dumps({'response':{'routeBsta':{'routeNo':'130','suptNo':'0',
            'bsta':[{'drct':'1','bstaNm':'S1','sqno':1,'bstaSrvcId':1,'lttd':35.0,'lgtd':128.0}]}}}), encoding='utf-8')
        bus = {'vhno':'5444','lttd':35.0,'lgtd':128.0,'pasgBstaSrvcId':1,'drctNm':'TEST','altrDtm':'UNVERIFIED'}
        for index, at in enumerate(('2026-10-15T10:00:00+00:00','2026-10-15T10:01:00+00:00')):
            frame = {'sourceMode':'LIVE','provider':'JINJU','parameters':{'routeNo':'130','suptNo':'0'},
                     'fetchedAt':at,'response':{'resultCode':'200','busLoc':{'bus':[bus]}}}
            (self.sources/f'{index+1:03d}-location-130-0.json').write_text(json.dumps(frame),encoding='utf-8')
        sample = {'stopName':'S1','state':'STOPPED','capturedAt':'2026-10-15T19:00:30+09:00',
                  'gpsTimeReportedAt':'2026-10-15T19:00:30+09:00','lat':35.0,'lng':128.0,'hAccuracyM':4,'vAccuracyM':6}
        self.packet = {'routeNo':'130','plate':'TEST 5444','boardAt':'2026-10-15T19:00:00+09:00',
                       'alightAt':'2026-10-15T19:02:00+09:00','device':{'model':'SYNTHETIC','androidVersion':'TEST'},'samples':[sample]}
        self.patch = patch.object(audit,'ROOT',self.root)
        self.patch.start()

    def tearDown(self):
        self.patch.stop()
        self.temp.cleanup()

    def test_matching_id_and_zero_distance_never_promote_identity_or_publish(self):
        result = audit.audit(self.packet,self.sources,self.stops)
        self.assertEqual(result['samples'][0]['distanceToPublicStopPointM'],0)
        self.assertEqual(result['samples'][0]['verificationResult'],'UNCERTAIN')
        self.assertFalse(result['samples'][0]['publicEligible'])
        self.assertEqual(result['decision'],'HOLD_FOR_LIVE_CONFIRMATION')
        self.assertEqual(len(result['samples'][0]['receiptBrackets']),2)
        self.packet['privateExtra']={'lat':35.0,'lng':128.0}
        serialized=json.dumps(audit.audit(self.packet,self.sources,self.stops))
        self.assertNotIn('"lat"',serialized)
        self.assertNotIn('"lng"',serialized)
        self.assertNotIn('privateExtra',serialized)
        summary=audit.share_summary(result)
        self.assertNotIn('samples',summary)
        self.assertNotIn('boardAtReported',summary)
        self.assertNotIn('captureTimeReported',json.dumps(summary))
        self.assertFalse(summary['individualGpsTimelinePersisted'])

    def test_exact_duplicate_sample_is_counted_once(self):
        self.packet['samples'] *= 2
        result = audit.audit(self.packet,self.sources,self.stops)
        self.assertEqual((result['inputSamples'],result['distinctSamples'],result['duplicateSamplesExcluded']),(2,1,1))

    def test_duplicate_source_id_is_held_without_nearest_selection(self):
        p=self.sources/'001-location-130-0.json'
        frame=json.loads(p.read_text(encoding='utf-8'))
        frame['response']['busLoc']['bus'] *= 2
        p.write_text(json.dumps(frame),encoding='utf-8')
        b=audit.audit(self.packet,self.sources,self.stops)['samples'][0]['receiptBrackets'][0]
        self.assertEqual(b['state'],'HOLD')
        self.assertNotIn('distanceToReportedDeviceFixM',b)

    def test_time_disagreement_and_onboard_outside_ride_are_flagged(self):
        self.packet['samples'][0].update(capturedAt='2026-10-15T18:59:00+09:00')
        flags=audit.audit(self.packet,self.sources,self.stops)['samples'][0]['qualityFlags']
        self.assertIn('REPORTED_GPS_TIME_DIFFERS_FROM_CAPTURE',flags)
        self.assertIn('ONBOARD_SAMPLE_OUTSIDE_REPORTED_RIDE',flags)
        self.assertIn('RECEIPT_WINDOW_NOT_BRACKETED',flags)

    def test_coordinate_accuracy_and_timezone_validation(self):
        self.assertAlmostEqual(audit.distance((0,0),(1,0)),111195.0802,places=3)
        for key,value in (('lat',91),('lng',float('nan')),('hAccuracyM',-1),('capturedAt','2026-10-15T19:00:30')):
            packet=deepcopy(self.packet)
            packet['samples'][0][key]=value
            with self.assertRaises(ValueError): audit.audit(packet,self.sources,self.stops)


if __name__ == '__main__':
    unittest.main()
