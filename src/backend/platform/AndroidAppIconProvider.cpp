// Pegasus Frontend
// Copyright (C) 2017-2018  Mátyás Mustoha
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program. If not, see <http://www.gnu.org/licenses/>.


#include "AndroidAppIconProvider.h"

#include <QHash>
#include <QMutex>
#include <QMutexLocker>
#include <QtAndroidExtras/QAndroidJniEnvironment>
#include <QtAndroidExtras/QAndroidJniObject>


AndroidAppIconProvider::AndroidAppIconProvider()
    : QQuickImageProvider(QQuickImageProvider::Image)
{}

QImage AndroidAppIconProvider::requestImage(const QString& id, QSize* size, const QSize&)
{
    // Extracting an icon is slow, and themes may ask for the same one repeatedly
    static QMutex mutex;
    static QHash<QString, QImage> cache;
    {
        QMutexLocker lock(&mutex);
        const auto it = cache.constFind(id);
        if (it != cache.constEnd()) {
            if (size)
                *size = it->size();
            return *it;
        }
    }

    static constexpr auto JNI_CLASS = "org/pegasus_frontend/android/MainActivity";
    static constexpr auto APPICON_METHOD = "appIcon";
    static constexpr auto APPICON_SIGNATURE = "(Ljava/lang/String;)[B";
    static constexpr auto APPICON_FMT = "PNG";

    QAndroidJniEnvironment jni_env;
    const auto jni_packagename = QAndroidJniObject::fromString(id);
    const auto jni_iconbytes_raw = QAndroidJniObject::callStaticObjectMethod(JNI_CLASS,
                                                                             APPICON_METHOD, APPICON_SIGNATURE,
                                                                             jni_packagename.object<jstring>());
    const auto jni_iconbytes_arr = jni_iconbytes_raw.object<jbyteArray>();
    if (!jni_iconbytes_arr)
        return QImage();

    const auto jni_iconbytes_len = jni_env->GetArrayLength(jni_iconbytes_arr);
    if (jni_iconbytes_len <= 0)
        return QImage();

    jbyte* const jni_iconbytes_p = jni_env->GetByteArrayElements(jni_iconbytes_arr, nullptr);
    if (!jni_iconbytes_p)
        return QImage();

    QImage image(QImage::fromData(reinterpret_cast<const uchar*>(jni_iconbytes_p), jni_iconbytes_len, APPICON_FMT));
    jni_env->ReleaseByteArrayElements(jni_iconbytes_arr, jni_iconbytes_p, JNI_ABORT);
    if (size)
        *size = image.size();

    QMutexLocker lock(&mutex);
    cache.insert(id, image);
    return image;
}
