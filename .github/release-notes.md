## Use Decisions API on ordinary app screens

Choose an OpenAI API key, open the target app and check **Use Decisions API on this screen (paid)** in the floating Goal composer. Describe the task and when to stop.

- The first planning step maps controls, asks for missing information or explains why it cannot proceed. Ordinary actions cannot replace the requested mapping.
- The decision loop no longer depends on game detection, texture or label count. The log distinguishes mapping, approval and the first image request.

Planning can incur charges before approval. Continuous image requests require separate approval. Check the rate and total request limit. The default cap is 100,000 attempts. Tested on synthetic UI data and simulated responses. Live paid calls remain unverified. [Setup and restrictions](https://github.com/fuba/anautomat/blob/v1.7.0-beta.12/docs/automation.md#visual-decision-loop)

Enable **Include beta updates** in **Settings → Updates** or install **anautomat.apk** below over your existing release.
