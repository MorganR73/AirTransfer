# Contributing to AirTransfer

Thanks for your interest in contributing to **AirTransfer**! 🎉
Every bug report, idea, and pull request is welcome.

## 📋 Table of Contents

- [Ways to Contribute](#-ways-to-contribute)
- [Reporting Bugs](#-reporting-bugs)
- [Suggesting Features](#-suggesting-features)
- [Development Setup](#-development-setup)
- [Pull Request Process](#-pull-request-process)
- [Code Style](#-code-style)
- [Commit Messages](#-commit-messages)

## 🤝 Ways to Contribute

- Report bugs
- Suggest features or UI improvements
- Improve documentation or translations
- Submit code fixes and enhancements

## 🐛 Reporting Bugs

Before opening a new issue, please check that it hasn't been reported yet.
When reporting, include:

- Device model and Android version (e.g. Samsung Galaxy A13, Android 14)
- AirTransfer version
- Steps to reproduce
- Expected vs. actual behavior
- Screenshots, screen recordings, or logs if possible

> AirTransfer relies on gestures, Bluetooth Low Energy, and Wi-Fi Direct, so
> device details matter a lot. Please always mention both the sender and
> receiver devices if the issue is about transfers.

## 💡 Suggesting Features

Open an issue describing:

- The problem you want to solve
- Your proposed solution
- Any alternatives you considered

Note that the **UI design is subject to change** and the **service bubble** is
still in its early stage (Mid-Fidelity), so UI feedback is especially welcome.

## 🛠 Development Setup

1. **Fork** the repository and clone your fork:

   ```bash
   git clone https://github.com/<your-username>/AirTransfer.git
   cd AirTransfer
   ```

2. Install dependencies:

   ```bash
   npm install
   ```

3. Run the app on a physical Android device:

   ```bash
   npx react-native run-android
   ```

**Testing tips**

- Transfers need **two physical Android devices**. Emulators can't test
  Bluetooth LE, Wi-Fi Direct, or camera-based gestures reliably.
- Test on different Android versions and, when possible, different
  manufacturers.

## 🔀 Pull Request Process

1. Create a branch from `main`:

   ```bash
   git checkout -b feat/your-feature-name
   ```

2. Make your changes in small, focused commits.
3. Test on a real device and make sure the app builds.
4. Push your branch and open a Pull Request.
5. In the PR description, explain **what** changed and **why**, and attach
   screenshots for UI changes.
6. Respond to review feedback. A maintainer will merge once approved.

Please keep each PR focused on a single change.

## 🎨 Code Style

- Follow the existing code style and project structure.
- Use clear, descriptive names for variables and functions.
- Keep UI strings in the translation files (the app supports language
  switching), not hardcoded.
- Make sure new UI works in both **light and dark mode**.

## 📝 Commit Messages

Use short, clear messages, ideally in this format:

```
type: short description
```

Common types: `feat`, `fix`, `docs`, `style`, `refactor`, `test`, `chore`.

Examples:

```
feat: add storage location picker
fix: crash when receiver app is in background
docs: update contributing guide
```

## 📜 License

By contributing, you agree that your contributions will be licensed under the
same license as this project.

Happy coding! 🚀
