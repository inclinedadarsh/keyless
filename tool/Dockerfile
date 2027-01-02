# Flutter + Android SDK toolchain, so nothing has to be installed on the host.
FROM eclipse-temurin:21-jdk-noble
ARG FLUTTER_VERSION=3.50.4
ARG FLUTTER_SHA256=42e2c5ae1fb14b1653570b17d5f7b30d11cc3fb412d03e695ef8150bb8abf468
ARG CMDLINE_TOOLS=13114758
ENV ANDROID_HOME=/opt/android ANDROID_SDK_ROOT=/opt/android
ENV PATH=/opt/flutter/bin:/opt/android/cmdline-tools/latest/bin:/opt/android/platform-tools:$PATH
RUN apt-get update && apt-get install -y --no-install-recommends \
      git curl unzip xz-utils zip ca-certificates libsqlite3-dev libglu1-mesa python3 fonts-dejavu-core \
    && rm -rf /var/lib/apt/lists/*
RUN curl -fsSL -o /tmp/f.tar.xz https://storage.googleapis.com/flutter_infra_release/releases/stable/linux/flutter_linux_${FLUTTER_VERSION}-stable.tar.xz \
    && echo "${FLUTTER_SHA256}  /tmp/f.tar.xz" | sha256sum -c - \
    && tar -xJf /tmp/f.tar.xz -C /opt && rm /tmp/f.tar.xz \
    && git config --system --add safe.directory '*'
RUN mkdir -p /opt/android/cmdline-tools && cd /tmp \
    && curl -fsSL -o c.zip https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS}_latest.zip \
    && unzip -q c.zip && mv cmdline-tools /opt/android/cmdline-tools/latest && rm c.zip \
    && yes | sdkmanager --licenses >/dev/null \
    && sdkmanager "platform-tools" "platforms;android-36" "build-tools;36.0.0" >/dev/null
# The container runs as the host user, who must be able to write the SDK caches.
RUN flutter config --no-analytics && flutter precache --android && chmod -R a+rwX /opt/flutter /opt/android
# What the plugins compile against. A layer of its own, since the NDK is large.
RUN for i in 1 2 3; do sdkmanager "platforms;android-35" "ndk;28.2.13676358" "cmake;3.22.1" >/dev/null && break; done \
    && chmod -R a+rwX /opt/android/platforms /opt/android/ndk /opt/android/cmake
ENV HOME=/home/dev
RUN mkdir -p /home/dev && chmod 777 /home/dev
WORKDIR /app
# Rust, for the TinyASR speech engine.
ARG RUST_VERSION=1.101.0
ENV RUSTUP_HOME=/opt/rustup CARGO_INSTALL_ROOT=/opt/cargo
RUN apt-get update && apt-get install -y --no-install-recommends gcc libc6-dev && rm -rf /var/lib/apt/lists/* \
    && curl -fsSL https://sh.rustup.rs | CARGO_HOME=/opt/cargo sh -s -- -y --no-modify-path --profile minimal \
         --default-toolchain ${RUST_VERSION} -t aarch64-linux-android -t x86_64-linux-android \
    && chmod -R a+rwX /opt/rustup /opt/cargo
ENV PATH=/opt/cargo/bin:$PATH
