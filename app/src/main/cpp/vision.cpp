#include <jni.h>
#include <opencv2/imgproc.hpp>
#include <algorithm>
#include <array>
#include <cmath>

namespace {
constexpr int side = 32, bins = 27;
struct Engine {
    cv::Mat bgra = cv::Mat(side, side, CV_8UC4);
    cv::Mat hsv = cv::Mat(side, side, CV_8UC3);
    std::array<int, side * side> labels{};

    void extract(JNIEnv* env, jintArray pixels, jfloatArray output) {
        env->GetIntArrayRegion(pixels, 0, side * side, reinterpret_cast<jint*>(bgra.data));
        cv::cvtColor(bgra, hsv, cv::COLOR_BGR2HSV);
        std::array<float, 32> f{};
        std::array<int, 180> hues{};
        int count = 0, edges[2]{}, pairs[2]{};
        for (int y = 0; y < side; ++y) {
            for (int x = 0; x < side; ++x) {
                int dx = x * 2 - 31, dy = y * 2 - 31;
                int i = y * side + x;
                labels[i] = -1;
                if (dx * dx + dy * dy > side * side) continue;
                ++count;
                auto p = hsv.at<cv::Vec3b>(y, x);
                int label;
                if (p[2] < 42 || p[1] < 68) {
                    label = p[2] < 65 ? 24 : p[2] < 175 ? 25 : 26;
                    ++f[label];
                } else {
                    float h = p[0] * (24.f / 180);
                    int k = static_cast<int>(h);
                    f[k] += 1 - (h - k);
                    f[(k + 1) % 24] += h - k;
                    label = static_cast<int>(h + .5f) % 24;
                    if (p[1] >= 100 && p[2] >= 55) ++hues[p[0]];
                }
                labels[i] = label;
                for (int axis = 0; axis < 2; ++axis) {
                    if ((axis ? y : x) < 2) continue;
                    int other = labels[i - (axis ? side * 2 : 2)];
                    if (other < 0) continue;
                    int diff = std::abs(other - label);
                    if (other < 24 && label < 24) diff = std::min(diff, 24 - diff) / 2;
                    edges[axis] += diff > 0;
                    ++pairs[axis];
                }
            }
        }
        for (int i = 0; i < bins; ++i) f[i] /= count;
        f[27] = float(edges[0]) / pairs[0];
        f[28] = float(edges[1]) / pairs[1];
        // Find densest circular arc, then refine its center across the red seam.
        int best = 0;
        for (int h = 0; h < 180; ++h) {
            int n = 0, sum = 0;
            for (int d = -9; d <= 9; ++d) {
                int weight = hues[(h + d + 180) % 180];
                n += weight;
                sum += d * weight;
            }
            if (n > best) {
                best = n;
                f[29] = std::fmod(180.f + h + float(sum) / n, 180.f);
            }
        }
        f[30] = float(best) / count;
        f[31] = labels[16 * side + 16];
        env->SetFloatArrayRegion(output, 0, 32, f.data());
    }
};
}

extern "C" JNIEXPORT void JNICALL
Java_app_simpletag_game_vision_Vision_extract(JNIEnv* env, jobject, jintArray pixels, jfloatArray output) {
    if (!pixels || !output || env->GetArrayLength(pixels) != 1024 || env->GetArrayLength(output) != 32) {
        env->ThrowNew(env->FindClass("java/lang/IllegalArgumentException"), "Invalid vision buffers");
        return;
    }
    // Kotlin serializes access. Scratch space is overwritten for every sample.
    static Engine engine;
    engine.extract(env, pixels, output);
    engine.bgra.setTo(0);
    engine.hsv.setTo(0);
    engine.labels.fill(0);
}
