import importlib.util
import unittest
from pathlib import Path
from unittest.mock import patch
from decimal import Decimal
from fractions import Fraction

path=Path(__file__).resolve().parent.parent/"gpu_worker"/"benchmark_vace.py"
spec=importlib.util.spec_from_file_location("benchmark_vace",path)
gpu=importlib.util.module_from_spec(spec);spec.loader.exec_module(gpu)

class GpuBenchmarkTests(unittest.TestCase):
    def test_estimated_compute_ceiling(self):
        self.assertEqual(gpu.bounds("2.09",1,15),Decimal("0.5225"))
        for rate,devices,minutes in [("nan",1,15),("0",1,20),("2",3,15),("2",1,61)]:
            with self.assertRaises(ValueError):gpu.bounds(rate,devices,minutes)
    def test_bounded_input_and_no_shell(self):
        p=Path("/example")
        args=gpu.build_command(p,p,p/"src.mp4",p/"mask.mp4",p/"result.mp4","Preserve face",720,1280,81,1,42,30)
        self.assertIn("vace-14B",args);self.assertIn("--src_mask",args);self.assertIn("720*1280",args);self.assertIn("--t5_cpu",args)
        with self.assertRaises(ValueError):gpu.build_command(p,p,p,p,p,"prompt",720,1280,85,1,42,30)
    def test_clip_mask_dimensions_and_frames_match(self):
        correct=(720,1280,Fraction(16),81)
        with patch.object(gpu,"probe",return_value=correct):
            self.assertEqual(gpu.validate_media("video","mask"),(720,1280,81))
        with patch.object(gpu,"probe",side_effect=[correct,(720,1280,Fraction(16),49)]):
            with self.assertRaises(ValueError):gpu.validate_media("video","mask")
