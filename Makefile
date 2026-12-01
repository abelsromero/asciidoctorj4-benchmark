# Shortcuts for the benchmarks. See README.adoc.

# The heap size and the garbage collector of the measured JVMs.
HEAP ?= 1g
GC ?= G1
# true also measures the native executable. It needs GraalVM.
NATIVE ?= false

GRADLE := ./gradlew
OPTIONS = -PbenchHeap=$(HEAP) -PbenchGc=$(GC) -PbenchNative=$(NATIVE)
PROFILERS := gc,mempool,cl,comp

# The short run examines operation only. Do not use its results to compare performance.
SHORT_JMH := -PjmhForks=1 -PjmhWarmups=1 -PjmhIterations=1
SHORT_REPORTS := build/reports/short
FULL_REPORTS := build/reports

.PHONY: help short full clean
# The measurements must not run at the same time.
.NOTPARALLEL:

help:
	@echo 'make short  Short run of all benchmark steps (2 to 3 minutes). Results: $(SHORT_REPORTS)'
	@echo 'make full   Full benchmark (more than 20 minutes). Results: $(FULL_REPORTS)'
	@echo 'make clean  Delete all build output, reports and results'
	@echo 'Options: HEAP=$(HEAP) GC=$(GC) NATIVE=$(NATIVE)'

short:
	$(GRADLE) jmh $(OPTIONS) -PbenchReports=$(SHORT_REPORTS) $(SHORT_JMH)
	$(GRADLE) jmh $(OPTIONS) -PbenchReports=$(SHORT_REPORTS) $(SHORT_JMH) -PjmhProfilers=$(PROFILERS)
	$(GRADLE) processBenchmark $(OPTIONS) -PbenchReports=$(SHORT_REPORTS) -Pruns=3
	$(GRADLE) benchmarkReport -PbenchReports=$(SHORT_REPORTS)
	@echo 'Report: $(SHORT_REPORTS)/benchmark/comparison.adoc'

full:
	$(GRADLE) jmh $(OPTIONS)
	$(GRADLE) jmh $(OPTIONS) -PjmhProfilers=$(PROFILERS)
	$(GRADLE) processBenchmark $(OPTIONS)
	$(GRADLE) benchmarkReport
	@echo 'Report: $(FULL_REPORTS)/benchmark/comparison.adoc'

clean:
	$(GRADLE) clean
