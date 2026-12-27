# Next round of the Transfer Calculator (package transfer)

1. Mode "both" must act like the Import Export Bus of Advanced AE, which the user named as the example: put stone into the export filter, leave the import
   filter empty: everything except stone goes from the container into the network, stone goes from the network into the container. Original SCC:
   `TransferCalculatorBlockEntity.returnsExport` (line 2088) and `allowed` (2069). Test exactly this example.
2. Shared limit: the original gives export only what import left over (`work`, line 1082). A container that is refilled all the time can starve the export.
   Ours keeps a part of each cycle for export when both have work, otherwise the same as the original.
3. Advanced AE also has "stock up to N" (Stock Export Bus). SCC has the same as "keep N in the container".