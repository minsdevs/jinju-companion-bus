import unittest
from concurrent_gps_audit import distance, rows, analyze
from collect_min48_routes import arrival_routes
from collect_min48_namjung import no_data


class ConcurrentEvidenceTests(unittest.TestCase):
    def test_hyphen_variant_dedup_and_stop_scope(self):
        d={'parameters':{'bstaSrvcId':'20013'},'httpStatus':200,'response':{'resultCode':'200','bstaArrival':[
            {'routeNo':'140-1','suptNo':'1'},{'routeNo':'140-1','suptNo':'1'},{'routeNo':'130','suptNo':'0'}]}}
        self.assertEqual(arrival_routes(d,'20013',False),{('140-1','1'),('130','0')})
        with self.assertRaises(ValueError): arrival_routes(d)

    def test_known_empty_is_not_generic_api_success(self):
        d={'httpStatus':200,'response':{'resultCode':'100','resultMsg':'[101] 요청하신 데이터가 존재하지 않습니다.'}}
        self.assertTrue(no_data(d))
        d['httpStatus']=403
        self.assertFalse(no_data(d))

    def test_wrong_route_and_duplicate_preserved(self):
        d={'parameters':{'routeNo':'130','suptNo':'0'},'httpStatus':200,'response':{'resultCode':'200','busLoc':{
            'routeNo':'130','suptNo':'0','bus':[{'vhno':'5422'},{'vhno':'5422'}]}}}
        self.assertEqual(len(rows(d,'130','0')),2)
        with self.assertRaises(ValueError): rows(d,'132','0')

    def test_geodesic_and_invalid_private_input(self):
        self.assertEqual(distance((0,0),(0,0)),0)
        self.assertAlmostEqual(distance((0,0),(0,1)),111194.927,places=2)
        with self.assertRaises(ValueError): analyze({'gpsTime':'2026-01-01T00:00:00','coordinates':[0,0]})


if __name__ == '__main__': unittest.main()
