# F-Droid Inclusion Guide for Annapurna

This document contains ready-to-use submission template for adding Annapurna to the official F-Droid main catalog.

---

## 1. F-Droid Official RFP Submission Template

Create a Request for Packaging on [F-Droid RFP GitLab](https://gitlab.com/fdroid/rfp/-/issues/new):

### Issue Title
```text
RFP: io.github.shashanks1011.annapurna
```

### Build Metadata (`fdroiddata` entry)
```yaml
Categories:
  - Time
  - Sports & Health
License: MIT
AuthorName: Shashank Singh
SourceCode: https://github.com/ShashankS1011/Annapurna
IssueTracker: https://github.com/ShashankS1011/Annapurna/issues

AutoName: Annapurna
Summary: Offline-first recipe vault, meal planner, and grocery list
Description: |-
  Annapurna is a privacy-first, offline recipe vault and kitchen assistant. Save family recipes, plan weekly meals, generate grocery lists, and use hands-free cooking mode with zero data tracking.

RepoType: git
Repo: https://github.com/ShashankS1011/Annapurna.git

Builds:
  - versionName: 3.1.1
    versionCode: 41
    commit: v3.1.1
    subdir: app
    gradle:
      - yes

AutoUpdateMode: Version v%v
UpdateCheckMode: Tags ^v[0-9.]+$
```
