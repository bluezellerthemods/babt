# BABT 0.9.30-galore Release Notes

## Upgrade focus
Full ArchitecturePlanner with civilization, Victorian palace/village, civic buildings,
industry yards, organic landscaping, and micro-detail systems layered onto the existing
`/aibuilder plan` and `/aibuilder edit` pipeline. Brigadier commands remain unchanged.

## Included systems
- Victorian palace (wings, towers, terrace, flanking cottages)
- Civilization district scaffolding + arterial roads + perimeter gates
- Civic: courthouse, grand library, guildhall/bank, clock tower, school, post office
- Industry: windmill, water tower, livestock yards, rail spur hooks
- Landscaping: custom trees, boulders, foundation skirts, moss, hedges
- Micro: market carts/stalls, street lamps, stoops, quoins, pediments, oriel bays
- Regional roles: capital, farming, underwater, hollow, prison
- Commercial size tiers in BuildProfile

## Build
```
gradlew.bat clean build
```

## Test prompts
- victorian palace with grand walls and a victorian village
- civilization with library market and farms
- cottage village with fountain plaza
