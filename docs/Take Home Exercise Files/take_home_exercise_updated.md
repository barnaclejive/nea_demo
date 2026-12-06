# Software Engineering Take-Home Exercise

## Overview

Thank you for taking the time to complete this exercise.

This assignment is designed to simulate a realistic engineering problem in the renewable energy industry. We want to understand how you approach ambiguous requirements, make technical decisions, use AI-assisted development tools, and communicate tradeoffs.

**We expect you to use AI-assisted development tools as part of this exercise.** We are not evaluating whether you can avoid AI; we are interested in how you use it, what you ask it to do, how you verify its output, and where human judgment is still required.

We expect this exercise to take approximately **2–3 hours**. We are not evaluating visual polish or completeness. If you run out of time, document what you would do next rather than continuing to build.

**We do not expect a perfect / production-level solution. We are interested in how you prioritize work under time constraints, make tradeoff decisions, and communicate your approach.**

---

## Business Problem

The Renewable Operations team monitors a fleet of wind farms across the United States.

Each turbine reports the following telemetry every 5 minutes:

- Power Output (kW)
- Wind Speed (m/s)
- Rotor Speed (RPM)
- Blade Pitch Angle (degrees)
- Gearbox Temperature (°C)

The fleet currently consists of:

- 10 wind farms
- 10–50 turbines per wind farm

The Operations team wants a solution that helps them:

- Monitor overall fleet health
- Compare performance across wind farms
- Investigate individual turbine performance
- Identify potentially anomalous turbine behavior
- View trends over time

Telemetry data may occasionally be delayed or missing.

The fleet is expected to grow significantly over the coming years.

---

## Provided Data

A small seed dataset has been provided to illustrate the expected data format.

The dataset includes:

- 10 wind farms with names and locations
- 2 turbines mapped to 2 of those farms
- 2 days of telemetry for those turbines

The telemetry data intentionally includes a few missing intervals, late-arriving records, and obvious anomalies.

Candidates may:

- Use the provided data as-is
- Expand the dataset
- Generate additional synthetic data
- Modify the data model if needed

You may use any tools, including AI-assisted development tools, to create or extend the dataset or solution.

---

## Your Task

Design and implement a solution that addresses the business problem.

The specific implementation is intentionally left open-ended. We are interested in the decisions you make and how you prioritize your work.

Examples of areas you may choose to address include:

- Data ingestion and storage
- Fleet and farm-level summaries
- Turbine-level visibility
- Geographic visualization
- Historical trend analysis
- Alerting or anomaly detection
- Scalability considerations

You are not expected to build a production-ready system.

---

## Deliverables

Please provide:

### 1. Working Solution

A runnable application, service, dashboard, or other solution of your choosing.

### 2. Design Overview

A brief document describing:

- Your overall architecture
- Key design decisions
- Assumptions you made
- Tradeoffs you considered
- How you would evolve the solution for a larger fleet

### 3. AI Usage Summary

Please describe:

- Which AI tools were used
- Example prompts or workflows
- What AI helped with
- What AI-generated output you accepted or modified
- Any limitations or mistakes you observed from the AI tools

### 4. Presentation

Be prepared to spend approximately 15–20 minutes walking through your solution during the interview process.

We may ask questions about:

- Design decisions
- Architecture
- Scalability
- Data modeling
- AI usage
- Future enhancements

---

## Evaluation Criteria

We will evaluate submissions based on:

- Problem-solving and technical judgment
- System design and architecture
- Code quality and maintainability
- Scalability and reliability considerations
- Effective use of AI-assisted development tools
- Communication of assumptions and tradeoffs
- Ability to connect technical decisions to business outcomes

There is no single "correct" solution. We are most interested in understanding how you think, prioritize, and make decisions.
