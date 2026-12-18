import { initials } from '../utils/format'
import Icon from './Icon'

interface UserAvatarProps {
  name: string
  profilePicture?: string | null
  anonymous?: boolean
  size?: 'sm' | 'md'
}

/** Shows the user's profile picture, or their initials when no picture exists. */
function UserAvatar({ name, profilePicture, anonymous = false, size = 'md' }: UserAvatarProps) {
  const className = `avatar${size === 'sm' ? ' avatar--sm' : ''}`
  if (anonymous) {
    return (
      <span className={`${className} avatar--anonymous`} aria-hidden="true">
        <Icon name="user" size={size === 'sm' ? 14 : 17} />
      </span>
    )
  }
  if (profilePicture) {
    return (
      <span className={`${className} avatar--photo`} aria-hidden="true">
        <img src={profilePicture} alt="" />
      </span>
    )
  }
  return (
    <span className={className} aria-hidden="true">
      {initials(name)}
    </span>
  )
}

export default UserAvatar
